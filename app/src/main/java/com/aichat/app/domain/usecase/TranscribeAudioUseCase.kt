package com.aichat.app.domain.usecase

import com.aichat.app.data.provider.DeepgramClient
import com.aichat.app.data.provider.WhisperClient
import com.aichat.app.data.repository.AuthRepository
import com.aichat.app.data.repository.DeepgramCredentials
import com.aichat.app.data.repository.SettingsRepository
import com.aichat.app.domain.model.ProviderType
import com.aichat.app.domain.model.SttEngine
import java.io.File

class TranscribeAudioUseCase(
    private val whisper: WhisperClient,
    private val deepgram: DeepgramClient,
    private val auth: AuthRepository,
    private val deepgramCredentials: DeepgramCredentials,
    private val settings: SettingsRepository,
) {
    suspend operator fun invoke(file: File, language: String? = null): Result<String> {
        return when (settings.settings.value.sttEngine) {
            SttEngine.NATIVE -> Result.failure(
                IllegalStateException("Cloud transcription is not enabled in Settings > Voice & speech."),
            )

            SttEngine.WHISPER -> {
                val config = auth.config(ProviderType.OPENAI)
                if (config.effectiveToken.isBlank()) {
                    Result.failure(
                        IllegalStateException("Add an OpenAI API key to use Whisper transcription."),
                    )
                } else {
                    whisper.transcribe(file, config, language)
                }
            }

            SttEngine.DEEPGRAM -> {
                val apiKey = deepgramCredentials.apiKey()
                if (apiKey.isBlank()) {
                    Result.failure(
                        IllegalStateException("Add a Deepgram API key in Settings > Voice & speech."),
                    )
                } else {
                    deepgram.transcribe(
                        file = file,
                        apiKey = apiKey,
                        language = language,
                        model = settings.settings.value.deepgramSttModel,
                    )
                }
            }
        }
    }
}
