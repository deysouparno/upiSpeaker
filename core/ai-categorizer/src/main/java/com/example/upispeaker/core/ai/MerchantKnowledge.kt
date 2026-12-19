package com.example.upispeaker.core.ai

import com.example.upispeaker.core.ai.MerchantRuleEntity
import com.example.upispeaker.core.ai.MerchantRuleEntity.Companion.DIRECTION_ANY
import com.example.upispeaker.core.ai.MerchantRuleEntity.Companion.SOURCE_AI
import com.example.upispeaker.core.ai.MerchantRuleEntity.Companion.SOURCE_USER
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.parsing.TransactionTextHints
import java.util.Locale
import kotlin.math.min

/** Highest score: the message's candidate key *is* the node's canonical key. */
private const val EXACT_KEY_SCORE = 100

/** The message named an alias (VPA, truncation, app spelling) of this node. */
private const val ALIAS_SCORE = 96

/** Every meaningful token of the node appears in the message. */
private const val FULL_COVERAGE_SCORE = 70
private const val PARTIAL_COVERAGE_MAX = 45
private const val WEAK_OVERLAP_BASE = 12
private const val MAX_FAMILIARITY_BONUS = 6

/** At or above this, the node answers without the model being called. */
internal const val MERCHANT_APPLY_THRESHOLD = 60

/** Below this a node is not worth a prompt line. */
private const val RETRIEVAL_FLOOR = 20

/** Deliberately tiny: the prompt carries a handful of *relevant* nodes, never the table. */
internal const val MERCHANT_RETRIEVAL_LIMIT = 3

/** A node must be this clearly related before new evidence is attached to it. */
private const val LEARNING_MATCH_THRESHOLD = 70

private const val AI_START_CONFIDENCE = 0.55f
private const val AI_CONFIDENCE_STEP = 0.15f
private const val AI_MAX_CONFIDENCE = 0.95f
private const val MAX_ALIASES = 8

/** Kept short on purpose: it is copied into the prompt whenever the node is retrieved. */
internal const val MERCHANT_SNIPPET_LIMIT = 80

/** Hard cap on the whole learned-context block, independent of the node cap. */
internal const val MERCHANT_CONTEXT_BUDGET = 420

/**
 * Turns a bank/UPI message into normalized merchant keys.
 *
 * UPI messages carry the payee in four different shapes — a VPA, a `UPI/DR/<REF>/NAME`
 * tail, a "to <name>" clause, or a bank sender id — so one merchant is reachable through
 * several keys. Normalization is deliberately lossy: reference numbers, amounts and
 * boilerplate ("towards", "debited", "avl bal") carry no merchant signal.
 */
internal object MerchantKeys {

    private val NOISE = setOf(
        "upi", "dr", "cr", "p2a", "p2m", "ref", "inr", "rs", "vpa", "imps", "neft", "rtgs",
        "payment", "payments", "paid", "pay", "to", "from", "towards", "sent", "received",
        "debited", "credited", "debit", "credit", "the", "and", "for", "via", "on", "at",
        "by", "your", "you", "has", "have", "been", "of", "is", "an", "a", "id", "txn",
        "trf", "transfer", "success", "successful", "bank", "ltd", "pvt", "limited", "co"
    )

    /** Lowercase, punctuation-free, noise-free; digit-bearing tokens are references. */
    fun normalize(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .split(' ')
            .filter { token ->
                token.any { it.isLetter() } && token.none { it.isDigit() } && token !in NOISE
            }
            .joinToString(" ")

    fun tokens(value: String): Set<String> =
        normalize(value).split(' ').filter { it.isNotEmpty() }.toSet()

    /** Every normalized key this message could be referring to. */
    fun candidates(input: CategorizationInput): Set<String> = buildSet {
        input.merchantOrVpa?.let { addAll(variantsOf(it)) }
        TransactionTextHints.extractName(input.rawMessage, input.direction)?.let {
            addAll(variantsOf(it))
        }
    }

    /**
     * The single best key to store a new node under. The extracted name wins because it is
     * the most stable part of a bank message; the parsed payee is the fallback.
     */
    fun learningKey(input: CategorizationInput): String? {
        val extracted = TransactionTextHints.extractName(input.rawMessage, input.direction)
        return listOfNotNull(extracted, input.merchantOrVpa)
            .asSequence()
            .map { normalize(it.substringBefore('@')) }
            .firstOrNull { it.isNotEmpty() }
    }

    private fun variantsOf(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val localPart = trimmed.substringBefore('@')
        return listOf(
            trimmed.lowercase(Locale.ROOT),
            normalize(trimmed),
            localPart.lowercase(Locale.ROOT),
            normalize(localPart)
        ).filter { it.isNotEmpty() }
    }
}

/**
 * Read-only view over the learned merchant nodes that answers two questions:
 * "do I already know this merchant?" and "which of the known merchants are worth telling
 * the model about for *this* message?".
 *
 * Retrieval is lexical rather than embedding-based: ML Kit's on-device GenAI exposes
 * generation only, and token scoring is deterministic, offline and explainable in the
 * inspector. The graph is scored in memory, but only [MERCHANT_RETRIEVAL_LIMIT] nodes ever
 * reach the prompt.
 */
class MerchantGraph(private val rules: List<MerchantRuleEntity>) {

    /**
     * The node that should answer without the model: clearly related (score gate) *and*
     * mature enough to be trusted (user-confirmed, or repeated AI agreement).
     */
    fun resolve(input: CategorizationInput): MerchantRuleEntity? =
        ranked(input).firstOrNull { (rule, score) ->
            score >= MERCHANT_APPLY_THRESHOLD && rule.canAutoApply
        }?.first

    fun bestMatch(input: CategorizationInput): Pair<MerchantRuleEntity, Int>? =
        ranked(input).firstOrNull()

    /**
     * Nodes related to this message, strongest first. Callers pass the result straight to
     * the prompt builder, which applies its own hard size cap.
     */
    fun retrieve(
        input: CategorizationInput,
        limit: Int = MERCHANT_RETRIEVAL_LIMIT,
        excludeKey: String? = null
    ): List<MerchantRuleEntity> = ranked(input)
        .filter { (rule, score) -> score >= RETRIEVAL_FLOOR && rule.normalizedKey != excludeKey }
        .map { it.first }
        .distinctBy { it.displayName.lowercase(Locale.ROOT) }
        .take(limit)

    /** True when [rule] clearly describes the merchant in [input]. */
    fun matches(
        input: CategorizationInput,
        rule: MerchantRuleEntity,
        threshold: Int = MERCHANT_APPLY_THRESHOLD
    ): Boolean = score(
        rule,
        input,
        MerchantKeys.candidates(input),
        MerchantKeys.tokens(input.rawMessage)
    ) >= threshold

    private fun ranked(input: CategorizationInput): List<Pair<MerchantRuleEntity, Int>> {
        val candidates = MerchantKeys.candidates(input)
        val messageTokens = MerchantKeys.tokens(input.rawMessage)
        return rules.asSequence()
            .map { it to score(it, input, candidates, messageTokens) }
            .filter { it.second > 0 }
            .sortedWith(
                compareByDescending<Pair<MerchantRuleEntity, Int>> { it.second }
                    .thenByDescending { it.first.confidence }
                    .thenByDescending { it.first.hits }
            )
            .toList()
    }

    private fun score(
        rule: MerchantRuleEntity,
        input: CategorizationInput,
        candidates: Set<String>,
        messageTokens: Set<String>
    ): Int {
        // Credit senders and debit payees are different populations: never cross them.
        if (rule.direction != DIRECTION_ANY &&
            !rule.direction.equals(input.direction.name, ignoreCase = true)
        ) {
            return 0
        }

        val base = when {
            rule.normalizedKey in candidates -> EXACT_KEY_SCORE
            rule.aliases.any { it in candidates } -> ALIAS_SCORE
            else -> coverageScore(rule, candidates, messageTokens)
        }
        if (base == 0) return 0

        // Frequent nodes win ties; whether a node may *answer* is decided by canAutoApply.
        return base + min(rule.hits, MAX_FAMILIARITY_BONUS)
    }

    private fun coverageScore(
        rule: MerchantRuleEntity,
        candidates: Set<String>,
        messageTokens: Set<String>
    ): Int {
        val ruleTokens = MerchantKeys.tokens("${rule.normalizedKey} ${rule.displayName}")
        if (ruleTokens.isEmpty()) return 0
        val haystack = messageTokens + candidates.flatMap { MerchantKeys.tokens(it) }
        val hits = ruleTokens.count { it in haystack }
        if (hits == 0) return 0
        val coverage = hits.toFloat() / ruleTokens.size
        return when {
            coverage >= 1f -> FULL_COVERAGE_SCORE + hits.coerceAtMost(10)
            coverage >= 0.6f -> (PARTIAL_COVERAGE_MAX * coverage).toInt()
            else -> WEAK_OVERLAP_BASE + hits
        }
    }
}

/**
 * Decides how a successful model verdict folds into the graph.
 *
 * New merchants start at [AI_START_CONFIDENCE] and only become answer-capable once the
 * model agrees with itself (confidence rises past 0.7 after a second sighting). User rules
 * are never modified, and a self-learned node that flips category is put back on probation
 * instead of being taught a contradiction.
 *
 * @return the node to upsert, or null when there is nothing safe to learn.
 */
internal fun planMerchantLearning(
    input: CategorizationInput,
    merchantName: String?,
    category: TransactionCategory,
    rules: List<MerchantRuleEntity>,
    now: Long = System.currentTimeMillis()
): MerchantRuleEntity? {
    val key = MerchantKeys.learningKey(input) ?: return null
    val existing = MerchantGraph(rules)
        .bestMatch(input)
        ?.takeIf { (_, score) -> score >= LEARNING_MATCH_THRESHOLD }
        ?.first

    if (existing == null) {
        val name = merchantName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return MerchantRuleEntity(
            normalizedKey = key,
            displayName = name,
            category = category,
            sampleSnippet = cleanMessageNoise(input.rawMessage).take(MERCHANT_SNIPPET_LIMIT),
            updatedAt = now,
            direction = input.direction.name,
            hits = 1,
            confidence = AI_START_CONFIDENCE,
            source = SOURCE_AI,
            lastUsedAt = now
        )
    }

    if (existing.isUserRule) return null

    if (existing.category != category) {
        return existing.copy(hits = 0, confidence = AI_START_CONFIDENCE, updatedAt = now)
    }

    return existing.copy(
        hits = existing.hits + 1,
        confidence = min(AI_MAX_CONFIDENCE, existing.confidence + AI_CONFIDENCE_STEP),
        aliases = mergeAliases(existing, key),
        updatedAt = now,
        lastUsedAt = now
    )
}

/**
 * A user correction always wins: it overwrites the matching node (even a self-learned one),
 * keeps its aliases and promotes it to full confidence.
 */
fun planUserCorrection(
    input: CategorizationInput,
    displayName: String,
    category: TransactionCategory,
    rules: List<MerchantRuleEntity>,
    now: Long = System.currentTimeMillis()
): MerchantRuleEntity? {
    val key = MerchantKeys.learningKey(input) ?: return null
    val name = displayName.trim().takeIf { it.isNotEmpty() } ?: return null
    val existing = MerchantGraph(rules)
        .bestMatch(input)
        ?.takeIf { (_, score) -> score >= LEARNING_MATCH_THRESHOLD }
        ?.first

    val snippet = cleanMessageNoise(input.rawMessage).take(MERCHANT_SNIPPET_LIMIT)
    return (existing ?: MerchantRuleEntity(
        normalizedKey = key,
        displayName = name,
        category = category,
        sampleSnippet = snippet,
        updatedAt = now,
        direction = input.direction.name
    )).copy(
        displayName = name,
        category = category,
        sampleSnippet = snippet,
        aliases = mergeAliases(existing, key),
        confidence = 1f,
        source = SOURCE_USER,
        updatedAt = now,
        lastUsedAt = now
    )
}

/** Aliases accumulate variants, but stay bounded so one node cannot grow forever. */
private fun mergeAliases(
    existing: MerchantRuleEntity?,
    key: String
): List<String> {
    val canonical = existing?.normalizedKey ?: key
    val displayAlias = existing?.let { MerchantKeys.normalize(it.displayName) }
    return (existing?.aliases.orEmpty() + listOfNotNull(key, displayAlias))
        .filter { it.isNotEmpty() && it != canonical }
        .distinct()
        .takeLast(MAX_ALIASES)
}

internal fun UpiTransaction.directionEnum(): TransactionDirection =
    if (direction == TransactionDirection.DEBIT.name) {
        TransactionDirection.DEBIT
    } else {
        TransactionDirection.CREDIT
    }

/** The exact input the graph and the model see for this row. */
fun UpiTransaction.categorizationInput(): CategorizationInput {
    val direction = directionEnum()
    return CategorizationInput(
        direction = direction,
        merchantOrVpa = vpa?.takeIf { it.isNotBlank() }
            ?: TransactionTextHints.extractName(rawInterceptedText, direction),
        rawMessage = rawInterceptedText,
        sourceApp = sourceApp
    )
}
