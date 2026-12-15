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
- MainActivity.kt — MainApp with bottom nav (Home/History)
- HomeScreen.kt — dashboard: today's collection, monthly breakdown, recent payments
- HistoryScreen.kt — history list grouped by month with FABs (Test/Clear)
- AiSpendSummaryScreen.kt — per-month spending breakdown by category
- CategoryDetailScreen.kt — payments of one category for a month + category reassignment
- PaymentTransactionItem.kt — ledger row
- BreakdownCard.kt — bar chart with weekly/monthly/quarterly/yearly dropdown
- UpiBottomBar.kt — custom compact bottom bar
- UpiNotificationService.kt — notification listener (UPI apps + bank SMS) + TTS + Room insert
- SmsTransactionFilter.kt — SMS pre-filter, amount/direction/ref/VPA extraction, account masking
- CreditSenderExtractor.kt — sender name/phone extraction from UPI credit notifications
- TransactionCategorizer.kt — keyword fallback + Gemini Nano structured-output categorizer
- PendingCategorizationProcessor.kt — foreground-only AI batch for PENDING_AI rows + regex hints
- MerchantKnowledge.kt — merchant knowledge graph: key normalization, alias/token resolution, bounded prompt retrieval, self-learning
- MerchantRule.kt — merchant graph node entity/DAO (aliases, direction, hits, confidence, source)
- TransactionInspectorScreen.kt — full-screen AI inspector (intercepted text, AI prompt/output, re-run, edit merchant/category, learn rule)
- AddManualTransactionScreen.kt — + CTA sheet (manual debit/credit + Import from SMS), entry forms
- SmsImportScreen.kt — SMS inbox picker; chosen message becomes a PENDING_AI transaction
- SmsInboxReader.kt — READ_SMS inbox query, transaction filtering, sender labels
- CategoryUi.kt / ui/Currency.kt / ui/theme/* — category icons, INR formatting, design tokens
- data/* — Room entity/dao/database with 90s deduplication
- ui/theme/* — Color/Theme with extended colors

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