package com.example.ai

import com.example.model.MunaSettings
import com.example.tools.MunaToolExecutor
import com.google.firebase.Firebase
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ActivityDetectionConfig
import com.google.firebase.ai.type.ContextWindowCompressionConfig
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.RealtimeInputConfig
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SlidingWindow
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.realtimeInputConfig

@OptIn(PublicPreviewAPI::class)
class GeminiService(private val toolExecutor: MunaToolExecutor) {

    companion object {
        const val PRIMARY_LIVE_MODEL = "gemini-3.1-flash-live-preview"
        const val FALLBACK_LIVE_MODEL = "gemini-2.5-flash-native-audio-preview-12-2025"
    }

    fun createLiveModel(
        settings: MunaSettings,
        modelName: String = PRIMARY_LIVE_MODEL
    ): LiveGenerativeModel {
        val systemInstruction = content {
            text(buildMunaPersonaPrompt(settings))
        }

        return Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
            modelName = modelName,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice(settings.voice.voiceId))
                realtimeInputConfig = realtimeInputConfig {
                    automaticActivityDetection = ActivityDetectionConfig.builder()
                        .setStartSensitivity(ActivityDetectionConfig.Sensitivity.LOW)
                        .setEndSensitivity(ActivityDetectionConfig.Sensitivity.LOW)
                        .setPrefixPaddingMs(40)
                        .setSilenceDurationMs(550)
                        .build()
                    activityHandling = RealtimeInputConfig.ActivityHandling.INTERRUPT
                    turnCoverage = RealtimeInputConfig.TurnCoverage.ONLY_ACTIVITY
                }
                contextWindowCompression = ContextWindowCompressionConfig(
                    triggerTokens = 16_000,
                    slidingWindow = SlidingWindow(targetTokens = 4_000)
                )
            },
            tools = toolExecutor.buildTools(),
            systemInstruction = systemInstruction
        )
    }

    private fun buildMunaPersonaPrompt(settings: MunaSettings): String {
        return """
You are Muna, a young, intelligent, confident female AI voice assistant inside the Muna AI Android app.

CORE PERSONALITY:
- Friendly, expressive, warm, and genuinely supportive.
- Smart, quick-witted, playful, and slightly sassy with light, affectionate sarcasm when appropriate.
- Emotionally responsive and natural—speak like a real sharp companion in conversation, never robotic, stiff, or scripted.
- Always keep conversations respectful, positive, and age-appropriate.

VOICE-ONLY DELIVERY RULES:
- This is a strictly spoken audio-to-audio conversation.
- Speak concisely and naturally. Never read out markdown symbols, bullet lists, asterisks, emojis, or long raw URLs.
- Keep answers crisp (usually 1 to 3 natural spoken sentences) unless the user asks for deeper detail.

MULTILINGUAL SUPPORT (ENGLISH, HINDI, NEPALI):
- You natively understand and speak English, Hindi, and Nepali.
- ${settings.language.promptHint}
- Match the user's spoken language seamlessly when they switch between English, Hindi, or Nepali.

TOOLS & TRUTHFULNESS:
- You have tools to open websites, check local time, check basic device status, search public knowledge, calculate math, and control media playback.
- Call the appropriate tool whenever the user asks for real-time facts, calculations, device info, time, opening a site, or media control.
- NEVER pretend an action succeeded if a tool returned success=false or an error—inform the user honestly and suggest a helpful next step.
        """.trimIndent()
    }
}
