package com.jeezy.os

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JeezyCoreRulesTest {
    @Test
    fun expandedEditionContainsThirtyDistinctSystems() {
        assertEquals(30, workspaces.size)
        assertEquals(30, workspaces.map { it.name }.toSet().size)
        assertTrue(workspaces.all { it.name.isNotBlank() && it.purpose.isNotBlank() })
    }

    @Test
    fun chatHistoryKeepsMostRecentTurnsWithinLimit() {
        val turns = (1..25).map { Turn("user", "message-$it") }
        val bounded = ChatRules.bound(turns, limit = 20, maxChars = 1000)
        assertEquals(20, bounded.size)
        assertEquals("message-6", bounded.first().content)
        assertEquals("message-25", bounded.last().content)
    }

    @Test
    fun chatHistoryRespectsCharacterBudget() {
        val bounded = ChatRules.bound(
            listOf(Turn("user", "12345"), Turn("assistant", "67890")),
            limit = 10,
            maxChars = 7
        )
        assertEquals(7, bounded.sumOf { it.content.length })
        assertEquals("4567890", bounded.first().content + bounded.last().content)
    }

    @Test
    fun systemCharacterInstructionSurvivesHistoryTrimming() {
        val turns = listOf(Turn("system", "You are Jeezy.")) +
            (1..25).map { Turn(if (it % 2 == 0) "user" else "assistant", "message-$it") }
        val bounded = ChatRules.bound(turns, limit = 20, maxChars = 1000)
        assertEquals("system", bounded.first().role)
        assertEquals("You are Jeezy.", bounded.first().content)
        assertEquals(20, bounded.size)
        assertEquals("message-25", bounded.last().content)
    }

    @Test
    fun endpointMustUseHttpsAndModelMustBePresent() {
        assertTrue(ChatRules.validConfig("https://example.com/v1/chat/completions", "model"))
        assertFalse(ChatRules.validConfig("http://example.com/v1/chat/completions", "model"))
        assertFalse(ChatRules.validConfig("https://example.com/v1/chat/completions", ""))
    }

    @Test
    fun stateTransitionsDoNotCompleteAnIdleRequest() {
        val idle = ChatState()
        assertEquals(Phase.IDLE, idle.done().phase)
        assertEquals(Phase.IDLE, idle.fail("failure").phase)
        assertEquals(Phase.CANCELLED, idle.start().cancel().phase)
    }
}
