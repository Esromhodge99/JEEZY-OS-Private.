package com.jeezy.os

import org.junit.Assert.*
import org.junit.Test

class ChatRulesTest {
    @Test fun boundsHistoryByCountAndCharacters() {
        val turns = listOf(Turn("user", "old"), Turn("assistant", "abcd"), Turn("user", "xyz"))
        assertEquals(listOf(Turn("assistant", "cd"), Turn("user", "xyz")), ChatRules.bound(turns, 2, 5))
    }
    @Test fun cancelledRequestsIgnoreLateResults() {
        val cancelled = ChatState().start().cancel()
        assertEquals(Phase.CANCELLED, cancelled.phase)
        assertEquals(cancelled, cancelled.done())
        assertEquals(cancelled, cancelled.fail("late"))
    }
    @Test fun errorsCanRetry() {
        val failed = ChatState().start().fail("HTTP 429")
        assertEquals(Phase.ERROR, failed.phase)
        assertEquals(Phase.RUNNING, failed.start().phase)
        assertEquals(Phase.DONE, failed.start().done().phase)
    }
    @Test fun configRequiresHttpsAndModel() {
        assertFalse(ChatRules.validConfig("http://example.com", "model"))
        assertFalse(ChatRules.validConfig("https://example.com", ""))
        assertTrue(ChatRules.validConfig("https://example.com", "model"))
    }
}
