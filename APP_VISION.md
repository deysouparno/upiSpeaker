# UPI Speaker — Vision & Plan

## Goal
Single-page Android app (Jetpack Compose) that listens to push notifications from UPI payment apps (Paytm, PhonePe, Google Pay, etc.), extracts received amount via regex, speaks it via TTS, stores transactions in Room DB, and displays a fintech-style ledger UI.

## Tech Stack
- UI: Jetpack Compose (Material 3)
- Arch: MVVM (ViewModel + StateFlow/Flow)
- Storage: Room
- Background: NotificationListenerService + Coroutines
- Build: Gradle Version Catalogs (libs.versions.toml) + KSP

## Key Files
- MainActivity.kt — MainApp with bottom nav (Home/History) and page stack
- TransactionViewModel.kt — app state owner: Room → StateFlow, categorization writes
- service/UpiNotificationService.kt — notification listener (UPI apps + bank SMS) + TTS + Room insert
- parsing/SmsTransactionFilter.kt — SMS pre-filter, amount/direction/ref/VPA extraction, account masking
- parsing/CreditSenderExtractor.kt — sender name/phone extraction from UPI credit notifications
- parsing/TransactionTextHints.kt — UPI/DR/<ref>/<name> hints + fallback title-casing
- parsing/SmsInboxReader.kt — READ_SMS inbox query, transaction filtering, sender labels
- ai/TransactionCategorizer.kt — categorization contract: input, result, availability, exception
- ai/CategorizationPrompt.kt — bounded prompt assembly + message noise cleaning
- ai/GeminiNanoCategorizer.kt — Gemini Nano structured-output categorizer
- ai/KeywordCategorizer.kt — offline keyword fallback
- ai/AiErrors.kt — failure description + retry policy
- ai/PendingCategorizationProcessor.kt — foreground-only AI batch for PENDING_AI rows
- ai/MerchantKnowledge.kt — merchant knowledge graph: key normalization, alias/token resolution, bounded prompt retrieval, self-learning
- data/MerchantRule.kt — merchant graph node entity/DAO (aliases, direction, hits, confidence, source)
- ui/screens/HomeScreen.kt — dashboard: today's collection, monthly breakdown, recent payments
- ui/screens/HistoryScreen.kt — history list grouped by month with FABs (Test/Clear)
- ui/screens/AiSpendSummaryScreen.kt — per-month spending breakdown by category
- ui/screens/CategoryDetailScreen.kt — payments of one category for a month + category reassignment
- ui/screens/TransactionInspectorScreen.kt — full-screen AI inspector (intercepted text, AI prompt/output, re-run, edit merchant/category, learn rule)
- ui/screens/AddManualTransactionScreen.kt — + CTA sheet (manual debit/credit + Import from SMS), entry forms
- ui/screens/SmsImportScreen.kt — SMS inbox picker; chosen message becomes a PENDING_AI transaction
- ui/components/PaymentTransactionItem.kt — ledger row
- ui/components/BreakdownCard.kt — bar chart with weekly/monthly/quarterly/yearly dropdown
- ui/components/UpiBottomBar.kt — custom compact bottom bar
- ui/CategoryUi.kt / ui/Currency.kt / ui/theme/* — category icons, INR formatting, design tokens
- data/* — Room entity/dao/database with 90s deduplication

## Notes
- JDK 17 required
- AGP 8.5.2, Kotlin 2.0.21, KSP 2.0.21-1.0.27
- Paytm pronunciation: "Pay T M"
- Dedup by rawMessage
- Dark/light theme via isSystemInDarkTheme
- Edge-to-edge enabled

## Future
- Settings tab
- Graphical charts
- More UPI apps