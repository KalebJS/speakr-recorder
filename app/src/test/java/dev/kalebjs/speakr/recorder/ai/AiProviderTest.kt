package dev.kalebjs.speakr.recorder.ai

import dev.kalebjs.speakr.recorder.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderTest {

    private fun complete(provider: AiProvider, key: String = "sk-test") = Settings(
        aiEnabled = true,
        aiProvider = provider,
        aiApiKey = key,
        aiModel = "some-model",
    )

    @Test
    fun `hosted providers need a key and a model`() {
        assertTrue(complete(AiProvider.OPENAI).aiConfigured)
        assertFalse(complete(AiProvider.OPENAI, key = "").aiConfigured)
        assertFalse(complete(AiProvider.OPENAI).copy(aiModel = "").aiConfigured)
    }

    @Test
    fun `ollama needs a model but no key`() {
        val settings = Settings(
            aiEnabled = true,
            aiProvider = AiProvider.OLLAMA,
            aiModel = "llama3.2",
            aiBaseUrlOverride = "192.168.1.5:11434",
        )

        assertTrue(settings.aiConfigured)
        val config = settings.aiConfig()
        assertEquals("http://192.168.1.5:11434/v1", config?.baseUrl)
        assertEquals("http://192.168.1.5:11434/v1/chat/completions", config?.chatUrl)
        assertEquals("http://192.168.1.5:11434/v1/models", config?.modelsUrl)
    }

    @Test
    fun `disabled means no config even when complete`() {
        val settings = complete(AiProvider.ANTHROPIC).copy(aiEnabled = false)

        assertFalse(settings.aiConfigured)
        assertNull(settings.aiConfig())
    }

    @Test
    fun `base urls get a scheme and lose a trailing slash`() {
        assertEquals("https://api.openai.com/v1", normalizeBaseUrl("https://api.openai.com/v1/"))
        assertEquals("http://192.168.1.5:11434", normalizeBaseUrl(" 192.168.1.5:11434 "))
        assertEquals("", normalizeBaseUrl("   "))
    }

    @Test
    fun `ollama appends only the missing v1 suffix`() {
        assertEquals("http://host:11434/v1", AiProvider.OLLAMA.resolveBaseUrl("http://host:11434"))
        assertEquals("http://host:11434/v1", AiProvider.OLLAMA.resolveBaseUrl("http://host:11434/v1"))
        assertEquals(
            "https://proxy.example.com/openai/v1",
            AiProvider.OLLAMA.resolveBaseUrl("https://proxy.example.com/openai/v1"),
        )
    }

    @Test
    fun `hosted providers keep the configured base`() {
        assertEquals("https://api.openai.com/v1", AiProvider.OPENAI.resolveBaseUrl(""))
        assertEquals(
            "https://gateway.example.com/v1",
            AiProvider.OPENAI.resolveBaseUrl("https://gateway.example.com/v1/"),
        )
    }

    @Test
    fun `stored names round trip and unknown names are ignored`() {
        AiProvider.entries.forEach { assertEquals(it, AiProvider.fromStored(it.name)) }
        assertNull(AiProvider.fromStored("nope"))
        assertNull(AiProvider.fromStored(null))
    }

    @Test
    fun `anthropic uses its native endpoints and trims secrets`() {
        val config = AiConfig.from(AiProvider.ANTHROPIC, "  sk-ant  ", "  claude-opus-5-5  ", "")

        assertEquals("sk-ant", config.apiKey)
        assertEquals("claude-opus-5-5", config.model)
        assertEquals("https://api.anthropic.com/v1/messages", config.chatUrl)
        assertEquals("https://api.anthropic.com/v1/models", config.modelsUrl)
    }
}
