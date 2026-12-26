package org.stypox.dicio.io.input.android_stt

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.stypox.dicio.di.LocaleManager
import org.stypox.dicio.io.input.InputEvent
import org.stypox.dicio.io.input.SttInputDevice
import org.stypox.dicio.io.input.SttState
import org.stypox.dicio.util.LocaleUtils

/**
 * Listens through the speech recognition service installed on the device (e.g. Google's), without
 * showing any popup. Useful for languages that have no Vosk model. Whether the audio is processed on
 * the device or on a server depends on the service.
 */
class AndroidSttInputDevice(
    private val context: Context,
    private val localeManager: LocaleManager,
    private val silencesBeforeStop: StateFlow<Int>,
) : SttInputDevice {

    private val _uiState = MutableStateFlow(
        if (findRecognitionService(context) == null) SttState.NotAvailable else SttState.Loaded
    )
    override val uiState: StateFlow<SttState> = _uiState

    // SpeechRecognizer can only be used on the main thread, so all of the fields below are only
    // accessed from there
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var recognizer: SpeechRecognizer? = null

    override fun tryLoad(thenStartListeningEventListener: ((InputEvent) -> Unit)?): Boolean {
        if (_uiState.value == SttState.NotAvailable) return false
        thenStartListeningEventListener?.let(::startListening)
        return true
    }

    override fun onClick(eventListener: (InputEvent) -> Unit) {
        if (_uiState.value == SttState.Listening || _uiState.value == SttState.WaitingForResult) {
            stopListening()
        } else {
            startListening(eventListener)
        }
    }

    override fun stopListening() {
        // the results collected so far will still be sent to the listener
        scope.launch { recognizer?.stopListening() }
    }

    override suspend fun destroy() {
        withContext(Dispatchers.Main) { destroyRecognizer() }
        scope.cancel()
    }

    private fun startListening(eventListener: (InputEvent) -> Unit) {
        scope.launch {
            if (_uiState.value == SttState.Listening
                || _uiState.value == SttState.WaitingForResult
            ) {
                return@launch
            }

            // search for the service every time, since the user may have changed or uninstalled it
            val service = findRecognitionService(context)
            if (service == null) {
                _uiState.value = SttState.NotAvailable
                return@launch
            }

            try {
                destroyRecognizer()
                recognizer = SpeechRecognizer.createSpeechRecognizer(context, service).apply {
                    setRecognitionListener(Listener(eventListener))
                    startListening(getIntent())
                }
                _uiState.value = SttState.WaitingForResult
            } catch (e: SecurityException) {
                Log.e(TAG, "Could not start speech recognition service $service", e)
                destroyRecognizer()
                _uiState.value = SttState.Loaded
                eventListener(InputEvent.Error(e))
            }
        }
    }

    private fun destroyRecognizer() {
        recognizer?.destroy()
        recognizer = null
    }

    private fun getIntent(): Intent {
        val silenceMillis = silencesBeforeStop.value * 1000L
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            .putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                LocaleUtils.withLikelyCountry(localeManager.locale.value).toLanguageTag()
            )
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                silenceMillis
            )
    }

    private inner class Listener(
        private val eventListener: (InputEvent) -> Unit
    ) : RecognitionListener {
        private var finished = false

        // some services call onError() after onResults(), or call them more than once
        private fun finish(event: InputEvent) {
            if (finished) return
            finished = true
            destroyRecognizer()
            _uiState.value = SttState.Loaded
            eventListener(event)
        }

        override fun onReadyForSpeech(params: Bundle?) {
            if (!finished) _uiState.value = SttState.Listening
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!finished && !text.isNullOrBlank()) eventListener(InputEvent.Partial(text))
        }

        override fun onResults(results: Bundle?) {
            val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.filterNotNull() ?: emptyList()
            val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
            // scores are negative if unavailable
            val hasScores = scores?.size == texts.size && scores.all { it >= 0 }
            finish(
                if (texts.all(String::isBlank)) InputEvent.None
                else InputEvent.Final(
                    texts.mapIndexed { i, text -> Pair(text, if (hasScores) scores!![i] else 1.0f) }
                )
            )
        }

        override fun onError(error: Int) {
            Log.w(TAG, "Speech recognition error $error")
            finish(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> InputEvent.None
                    else -> InputEvent.Error(SpeechRecognitionException(error))
                }
            )
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    class SpeechRecognitionException(errorCode: Int) : Exception(
        "The speech recognition service of the device failed with error " + when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO -> "ERROR_AUDIO"
            SpeechRecognizer.ERROR_CLIENT -> "ERROR_CLIENT"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "ERROR_INSUFFICIENT_PERMISSIONS"
            SpeechRecognizer.ERROR_NETWORK -> "ERROR_NETWORK"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ERROR_RECOGNIZER_BUSY"
            SpeechRecognizer.ERROR_SERVER -> "ERROR_SERVER"
            12 -> "ERROR_LANGUAGE_NOT_SUPPORTED"
            13 -> "ERROR_LANGUAGE_UNAVAILABLE"
            else -> errorCode.toString()
        }
    )

    companion object {
        private val TAG = AndroidSttInputDevice::class.simpleName

        /**
         * Returns the service chosen by the user in system settings, or any other one if that's
         * Dicio itself, since Dicio's service would in turn ask this class to listen.
         */
        fun findRecognitionService(context: Context): ComponentName? {
            val services = context.packageManager
                .queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
                .mapNotNull { it.serviceInfo }
                .filter { it.packageName != context.packageName }
                .map { ComponentName(it.packageName, it.name) }
            val chosen = Settings.Secure
                .getString(context.contentResolver, "voice_recognition_service")
                ?.let(ComponentName::unflattenFromString)
            return services.firstOrNull { it == chosen } ?: services.firstOrNull()
        }
    }
}
