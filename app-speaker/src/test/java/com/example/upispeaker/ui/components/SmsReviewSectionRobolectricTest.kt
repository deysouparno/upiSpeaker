package com.example.upispeaker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import com.example.upispeaker.core.database.SmsReviewEntity
import com.example.upispeaker.core.ui.theme.UpiSpeakerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SmsReviewSectionRobolectricTest {

    @get:Rule
    val compose = createComposeRule()

    private fun candidate(body: String, reason: String = "MISSING_DIRECTION") = SmsReviewEntity(
        id = body.hashCode().toLong(),
        sender = "HDFCBK",
        maskedBody = body,
        suggestedAmount = "500.00",
        suggestedDirection = "DEBIT",
        reason = reason,
        capturedAt = 1_000L
    )

    @Test
    fun twoConsumersOfTheSameList_showTheSameCountAndItems() {
        val first = candidate("Rs 500 debited from a/c XXXX")
        val second = candidate("Rs 200 credited to a/c XXXX", reason = "CONFLICTING_DIRECTION")
        val candidates = listOf(first, second)

        compose.setContent {
            UpiSpeakerTheme {
                Column {
                    // Home and History both render this component with the same flow.
                    SmsReviewSection(candidates, {}, {}, {})
                    SmsReviewSection(candidates, {}, {}, {})
                }
            }
        }

        compose.onAllNodesWithText("Needs review").assertCountEquals(2)
        compose.onAllNodesWithText(first.maskedBody).assertCountEquals(2)
        compose.onAllNodesWithText(second.maskedBody).assertCountEquals(2)
        compose.onAllNodesWithText("Direction unclear").assertCountEquals(2)
        compose.onAllNodesWithText("Debit and credit both mentioned").assertCountEquals(2)
    }

    @Test
    fun resolvingFromOneConsumer_updatesBothConsumers() {
        val first = candidate("Rs 500 debited from a/c XXXX")
        val second = candidate("Rs 200 credited to a/c XXXX", reason = "CONFLICTING_DIRECTION")
        var candidates by mutableStateOf(listOf(first, second))

        compose.setContent {
            UpiSpeakerTheme {
                Column {
                    // The same persisted list backs Home and History.
                    SmsReviewSection(
                        candidates = candidates,
                        onConfirm = { candidates = candidates - it },
                        onDismiss = { candidates = candidates - it },
                        onOpenReview = {}
                    )
                    SmsReviewSection(
                        candidates = candidates,
                        onConfirm = { candidates = candidates - it },
                        onDismiss = { candidates = candidates - it },
                        onOpenReview = {}
                    )
                }
            }
        }

        compose.onAllNodesWithText(first.maskedBody).assertCountEquals(2)
        // Confirm in the first consumer only.
        compose.onAllNodesWithText("Add")[0].performClick()

        compose.onAllNodesWithText(first.maskedBody).assertCountEquals(0)
        compose.onAllNodesWithText(second.maskedBody).assertCountEquals(2)
    }
}
