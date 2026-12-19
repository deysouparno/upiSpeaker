package com.example.upispeaker

import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AnnouncementQueueTest {

    @Test
    fun twoAnnouncements_runSequentially_andNeverOverlap() = runBlocking {
        val queue = AnnouncementQueue()
        val events = mutableListOf<String>()

        val first = launch {
            queue.run {
                events += "first-start"
                delay(100)
                events += "first-end"
            }
        }
        val second = launch {
            queue.run {
                events += "second-start"
                delay(10)
                events += "second-end"
            }
        }
        joinAll(first, second)

        // The second announcement only starts once the first restored its audio state.
        assertEquals(
            listOf("first-start", "first-end", "second-start", "second-end"),
            events
        )
    }
}
