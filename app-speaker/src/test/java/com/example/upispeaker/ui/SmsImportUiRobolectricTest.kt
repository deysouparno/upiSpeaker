package com.example.upispeaker.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.upispeaker.core.database.SmsReviewEntity
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.ui.screens.AddTransactionOptionSheet
import com.example.upispeaker.core.ui.theme.UpiSpeakerTheme
import com.example.upispeaker.sms.SmsImportResult
import com.example.upispeaker.sms.SmsPasteDraft
import com.example.upispeaker.ui.components.SmsReviewSection
import com.example.upispeaker.ui.screens.SmsImportScreen
import com.example.upispeaker.ui.screens.SmsPasteScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SmsImportUiRobolectricTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun addSheet_offersBothImportAndPasteEntryPoints() {
        var importSms = false
        var pasteSms = false

        compose.setContent {
            UpiSpeakerTheme {
                AddTransactionOptionSheet(
                    onDismiss = {},
                    onSelect = {},
                    onImportSms = { importSms = true },
                    onPasteSms = { pasteSms = true }
                )
            }
        }

        compose.onNodeWithText("Paste SMS").performClick()
        assertTrue(pasteSms)
        compose.onNodeWithText("Import from SMS").performClick()
        assertTrue(importSms)
    }

    @Test
    fun importScreen_hasPasteEntryPointAndBackNavigation() {
        var pasteSms = false
        var back = false

        compose.setContent {
            UpiSpeakerTheme {
                SmsImportScreen(
                    onBack = { back = true },
                    onPasteSms = { pasteSms = true },
                    transactions = emptyList(),
                    reviewCandidates = emptyList(),
                    learnedRules = emptyList(),
                    onConfirmReview = { _, _, _, _ -> },
                    onDismissReview = {},
                    onRememberSender = {},
                    onDeleteLearnedRule = {}
                )
            }
        }

        compose.onNodeWithText("Paste SMS").performClick()
        assertTrue(pasteSms)
        compose.onNodeWithContentDescription("Back").performClick()
        assertTrue(back)
    }

    @Test
    fun pasteScreen_parsesEditsConfirmsAndCancels() {
        var captured: SmsPasteDraft? = null

        compose.setContent {
            UpiSpeakerTheme {
                SmsPasteScreen(
                    onBack = {},
                    onAddPayment = { draft, onResult ->
                        captured = draft
                        onResult(SmsImportResult.Added(1))
                    }
                )
            }
        }

        compose.onNodeWithTag("sms-paste-input")
            .performTextInput("Rs 500 debited from a/c XX1234")
        compose.onNodeWithTag("sms-paste-parse").performClick()

        compose.onNodeWithTag("sms-paste-amount").performScrollTo().performTextClearance()
        compose.onNodeWithTag("sms-paste-amount").performTextInput("750.50")
        compose.onNodeWithText("Credit").performScrollTo().performClick()
        compose.onNodeWithTag("sms-paste-merchant").performScrollTo().performTextInput("Shop")
        compose.onNodeWithTag("sms-paste-add").performScrollTo().performClick()

        assertEquals("750.50", captured!!.amount)
        assertEquals(TransactionDirection.CREDIT, captured!!.direction)
        assertEquals("Shop", captured!!.merchantOrVpa)
        compose.onNodeWithText("Payment added to the ledger.").assertExists()

        compose.onNodeWithTag("sms-paste-cancel").performScrollTo().performClick()
        compose.onNodeWithTag("sms-paste-add").assertDoesNotExist()
    }

    @Test
    fun pasteScreen_reportsADuplicateInsteadOfSavingAgain() {
        compose.setContent {
            UpiSpeakerTheme {
                SmsPasteScreen(
                    onBack = {},
                    onAddPayment = { _, onResult ->
                        onResult(SmsImportResult.AlreadyAdded(42L))
                    }
                )
            }
        }

        compose.onNodeWithTag("sms-paste-input")
            .performTextInput("Rs 500 debited from a/c XX1234")
        compose.onNodeWithTag("sms-paste-parse").performClick()
        compose.onNodeWithTag("sms-paste-add").performScrollTo().performClick()

        compose.onNodeWithText("Already added - this payment is already in the ledger.")
            .assertExists()
    }

    @Test
    fun reviewSection_confirmsAndDismissesFromTheSharedList() {
        val candidate = SmsReviewEntity(
            id = 7,
            sender = "HDFCBK",
            maskedBody = "Rs 500 debited from a/c XXXX",
            suggestedAmount = "500.00",
            suggestedDirection = "DEBIT",
            reason = "MISSING_DIRECTION",
            capturedAt = 1_000L
        )
        var confirmed: SmsReviewEntity? = null
        var dismissed: SmsReviewEntity? = null

        compose.setContent {
            UpiSpeakerTheme {
                SmsReviewSection(
                    candidates = listOf(candidate),
                    onConfirm = { confirmed = it },
                    onDismiss = { dismissed = it },
                    onOpenReview = {}
                )
            }
        }

        compose.onNodeWithText("Add").performClick()
        assertEquals(candidate, confirmed)
        assertNull(dismissed)

        compose.onNodeWithContentDescription("Dismiss review item").performClick()
        assertEquals(candidate, dismissed)
    }

    @Test
    fun pasteScreen_backReturnsToTheCaller() {
        var back = false

        compose.setContent {
            UpiSpeakerTheme {
                SmsPasteScreen(onBack = { back = true }, onAddPayment = { _, _ -> })
            }
        }

        compose.onNodeWithContentDescription("Back").performClick()
        assertTrue(back)
    }
}
