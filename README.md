# UPI Speaker

An offline-first Android app that turns UPI payment notifications into a spoken, categorized ledger. It listens for incoming payments from UPI apps (PhonePe, Google Pay, Paytm, …) and outgoing payments from bank SMS (no `READ_SMS` permission needed), announces incoming payments aloud, and stores everything in a local Room database. When the app is in the foreground, on-device AI (Google ML Kit GenAI / Gemini Nano) extracts the counterparty name and assigns a category — nothing leaves the device.

## Features

- **Payment capture**
  - Credits from UPI apps (Paytm, PhonePe, PhonePe Business, Google Pay, Google Pay Business, Paytm Business)
  - Debits from SMS apps (Google Messages, Samsung Messages, AOSP/Xiaomi/Oppo/Vivo/Realme Messages, OnePlus Messages, SMS Organizer)
  - No SMS permission: bank SMS are read from existing message notifications
  - OTP / failed / declined / balance / promotional messages are filtered out
  - Bank account numbers are masked before storage or AI processing
  - 90-second + UPI-ref deduplication; UPI-app credits and bank-SMS debits can't both record the same payment
- **Voice** — incoming payments announced via TextToSpeech ("Rupees N received on PhonePe")
- **On-device AI (foreground only)** — pending transactions are processed when the app opens and reactively as new ones arrive:
  - Cleaned recipient / sender name extraction, incl. Indian formats like `UPI/DR/<UTR>/<NAME>`, VPA handles, business aliases (`BUNDL TECHNOLOGIES` → Swiggy)
  - Category assignment from 14 categories
  - Keyword-based fallback when Gemini Nano isn't available
  - AI inspector on any payment (tap or long-press): raw intercepted text, exact prompt sent, raw model output, re-run AI, edit category
- **Ledger** — Home + History tabs, month grouping, All / Received / Spent filters, per-month **AI Spend Summary**, per-category detail, weekly/monthly/quarterly/yearly breakdown bars, sender/payee titles, `Manual`/`Offline` tags
- **Manual entries** — `+` in the bottom bar → Add Expense or Add Payment Received (amount, date, category, merchant/sender, payment medium)
- **Today's Collection** — today's incoming, payment count, average, and today's spend

## Tech stack

- Kotlin + Jetpack Compose (Material 3)
- MVVM: `ViewModel` + `StateFlow` / `Flow`
- Room for local persistence
- `NotificationListenerService` + Coroutines
- `TextToSpeech`
- **ML Kit GenAI Prompt API** (`com.google.mlkit:genai-prompt`, Gemini Nano, `@Generable` structured output)
- Gradle Version Catalogs + KSP

Requires a device / OS supporting Google AICore + Gemini Nano for AI enhancement; the app works fully offline otherwise.

## Requirements

- JDK 17
- Android SDK, `compileSdk` 35, `minSdk` 31
- AGP 8.5.2, Kotlin 2.0.21, KSP 2.0.21-1.0.27, Gradle 9.5.0
- Build note: `-Xskip-metadata-version-check` is set because `genai-prompt` ships Kotlin 2.4 metadata while this project is on Kotlin 2.0.21 (no KSP release for Kotlin 2.4 yet)

## Setup

```bash
git clone <your-repo-url>
cd UpiSpeaker
./gradlew assembleDebug
```

1. Install the app.
2. Grant **Notification access** (Settings → Apps → Special app access → Notification access), or tap **Grant Permission** on History.
3. Receive or send a UPI payment, or tap **Test** / `+` on a debug build to add sample data.

## Building release APKs

Release builds are signed with the committed **test-only keystore** (never use it for Play Store uploads):

```bash
./gradlew assembleRelease
# output: app/build/outputs/apk/release/app-release.apk
```

```properties
# app/keystore/test-release.jks
storePassword=upispeaker
keyPassword=upispeaker
keyAlias=upispeaker-test
```

For production, create a private keystore, move the credentials to `local.properties` / CI secrets, and point `app/build.gradle.kts` at them.

Release builds omit the debug-only `Clear` / `Test` FABs on History.

## Screens

| Screen | What it shows |
|---|---|
| **Home** | Today's collection + spend, AI Spend Summary preview, breakdown chart, recent payments |
| **History** | All transactions grouped by month, filters, month → AI Spend Summary; `Clear` / `Test` FABs in debug; `+` add |
| **AI Spend Summary** | Per-month income/spend, spending by category with % share |
| **Category Detail** | All payments in one category for a month |
| **Add Manual Transaction** | Manual debit / credit entry |
| **Transaction Inspector** | Raw message → AI prompt → AI output telemetry, re-run, re-categorize |

## Transaction categories

Money Transfer · Insurance · Bill Payments · Food · Shopping · Groceries · Fuel · Miscellaneous · Entertainment · Investment · Business Expense · Cashback · Services · Travel

## Project layout

```
app/src/main/java/com/example/upispeaker/
  MainActivity.kt                 navigation + shared inspector
  HomeScreen.kt                   dashboard
  HistoryScreen.kt                transaction list
  AiSpendSummaryScreen.kt         monthly breakdown
  CategoryDetailScreen.kt         per-category payments
  PaymentTransactionItem.kt       ledger row
  BreakdownCard.kt                bar chart
  UpiBottomBar.kt                 bottom nav + `+`
  AddManualTransactionScreen.kt   manual entry
  TransactionInspectorDialog.kt   AI inspector
  UpiNotificationService.kt       background capture (no AI), TTS
  ForegroundAiProcessor.kt        on-device AI processing
  TransactionCategorizer.kt       keyword + Gemini Nano categorizer
  SmsTransactionFilter.kt         bank SMS parser + privacy masking
  CreditSenderExtractor.kt        credit sender name/number extraction
  TransactionViewModel.kt         ViewModel
  data/                           Room entity, DAO, database
  ui/theme/                       colors, typography, theme
  ui/Currency.kt                  INR formatting (tabular figures)
app/src/test/                     unit tests
```

## Privacy

- All parsing, categorization, storage and voice output happen on device
- Bank account numbers are masked; OTPs are discarded
- No payment content is sent to any cloud service; Gemini Nano inference is on-device
- The test keystore in `app/keystore/` is for test builds only
