package com.jeezy.os

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatClientAuthTest {
    private val client = ChatClient()

    @Test fun openAiStyleRequestInjectsBearerAuthorizationHeader() {
        assertEquals("Authorization" to "Bearer sk-test-token",
            client.credentialHeader("https://api.openai.com/v1/chat/completions", "  Bearer sk-test-token  "))
    }

    @Test fun nativeGeminiRequestInjectsGoogleApiKeyHeader() {
        assertEquals("x-goog-api-key" to "AIza-test-token",
            client.credentialHeader("https://generativelanguage.googleapis.com/v1beta/models/gemini-test:generateContent", "AIza-test-token"))
    }
}
