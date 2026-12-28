package com.example.aivoicekeyboard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AIVoiceKeyboardService : InputMethodService() {

    private var speechRecognizer: SpeechRecognizer? = null
    private var currentMode: AIMode = AIMode.NORMAL
    private var isListening: Boolean = false
    private var isProcessing: Boolean = false

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var btnModeNormal: MaterialButton? = null
    private var btnModeRefine: MaterialButton? = null
    private var btnModeTranslate: MaterialButton? = null
    private var btnMic: ImageButton? = null
    private var btnBackspace: ImageButton? = null
    private var btnSpace: MaterialButton? = null
    private var btnEnter: MaterialButton? = null
    private var tvStatus: TextView? = null

    private val deleteRepeatRunnable = object : Runnable {
        override fun run() {
            performBackspace()
            mainHandler.postDelayed(this, REPEAT_DELETE_INTERVAL_MS)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateInputView(): View {
        val themedContext = ContextThemeWrapper(this, R.style.Theme_AIVoiceKeyboard)
        val keyboardView = layoutInflater.cloneInContext(themedContext)
            .inflate(R.layout.keyboard_view, null)

        btnModeNormal = keyboardView.findViewById(R.id.btnModeNormal)
        btnModeRefine = keyboardView.findViewById(R.id.btnModeRefine)
        btnModeTranslate = keyboardView.findViewById(R.id.btnModeTranslate)
        btnMic = keyboardView.findViewById(R.id.btnMic)
        btnBackspace = keyboardView.findViewById(R.id.btnBackspace)
        btnSpace = keyboardView.findViewById(R.id.btnSpace)
        btnEnter = keyboardView.findViewById(R.id.btnEnter)
        tvStatus = keyboardView.findViewById(R.id.tvStatus)

        btnModeNormal?.setOnClickListener { selectMode(AIMode.NORMAL) }
        btnModeRefine?.setOnClickListener { selectMode(AIMode.REFINE) }
        btnModeTranslate?.setOnClickListener { selectMode(AIMode.TRANSLATE) }

        btnMic?.setOnClickListener {
            if (isProcessing) return@setOnClickListener
            if (isListening) {
                stopListening()
            } else {
                startListening()
            }
        }

        btnBackspace?.setOnClickListener { performBackspace() }
        btnBackspace?.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    mainHandler.removeCallbacks(deleteRepeatRunnable)
                    mainHandler.postDelayed(deleteRepeatRunnable, REPEAT_DELETE_INITIAL_DELAY_MS)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(deleteRepeatRunnable)
                }
            }
            false
        }

        btnSpace?.setOnClickListener {
            currentInputConnection?.commitText(" ", 1)
        }

        btnEnter?.setOnClickListener {
            val ic = currentInputConnection ?: return@setOnClickListener
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }

        selectMode(currentMode)
        ensureSpeechRecognizer()
        return keyboardView
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        mainHandler.removeCallbacks(deleteRepeatRunnable)
        if (isListening) {
            speechRecognizer?.cancel()
            isListening = false
            updateMicVisualState()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(deleteRepeatRunnable)
        serviceScope.cancel()
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
    }

    private fun selectMode(mode: AIMode) {
        currentMode = mode
        btnModeNormal?.isSelected = mode == AIMode.NORMAL
        btnModeRefine?.isSelected = mode == AIMode.REFINE
        btnModeTranslate?.isSelected = mode == AIMode.TRANSLATE

        if (!isListening && !isProcessing) {
            val label = when (mode) {
                AIMode.NORMAL -> getString(R.string.status_ready_normal)
                AIMode.REFINE -> getString(R.string.status_ready_refine)
                AIMode.TRANSLATE -> getString(R.string.status_ready_translate)
            }
            setStatus(label)
        }
    }

    private fun ensureSpeechRecognizer(): SpeechRecognizer? {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setStatus(getString(R.string.status_speech_unavailable))
            return null
        }

        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(recognitionListener)
            }
        }
        return speechRecognizer
    }

    private fun startListening() {
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasAudioPermission) {
            setStatus(getString(R.string.status_mic_permission_needed))
            return
        }

        val recognizer = ensureSpeechRecognizer() ?: return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, LOCALE_BN_BD)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LOCALE_BN_BD)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        isListening = true
        updateMicVisualState()
        setStatus(getString(R.string.status_listening))
        recognizer.startListening(intent)
    }

    private fun stopListening() {
        isListening = false
        updateMicVisualState()
        setStatus(getString(R.string.status_finalizing))
        speechRecognizer?.stopListening()
    }

    private fun handleRecognizedText(rawText: String) {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) {
            setStatus(getString(R.string.status_no_speech))
            return
        }

        if (currentMode == AIMode.NORMAL) {
            commitText(cleaned)
            setStatus(getString(R.string.status_committed_normal))
            return
        }

        val prefs = getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        val apiKey = prefs.getString(MainActivity.KEY_GEMINI_API_KEY, "").orEmpty()

        if (apiKey.isBlank()) {
            commitText(cleaned)
            setStatus(getString(R.string.status_no_key_fallback))
            return
        }

        isProcessing = true
        updateMicVisualState()
        setStatus(
            if (currentMode == AIMode.REFINE) {
                getString(R.string.status_refining)
            } else {
                getString(R.string.status_translating)
            }
        )

        val modeSnapshot = currentMode
        serviceScope.launch {
            val result = GeminiHelper.processText(cleaned, modeSnapshot, apiKey)
            isProcessing = false
            updateMicVisualState()
            commitText(result)

            val doneMessage = when {
                result == cleaned && modeSnapshot != AIMode.NORMAL ->
                    getString(R.string.status_fallback_committed)
                modeSnapshot == AIMode.REFINE ->
                    getString(R.string.status_committed_refined)
                else ->
                    getString(R.string.status_committed_translated)
            }
            setStatus(doneMessage)
        }
    }

    private fun commitText(text: String) {
        val ic = currentInputConnection ?: return
        ic.commitText("$text ", 1)
    }

    private fun performBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
    }

    private fun updateMicVisualState() {
        btnMic?.isSelected = isListening
        btnMic?.isEnabled = !isProcessing
        btnMic?.alpha = if (isProcessing) 0.55f else 1.0f
    }

    private fun setStatus(message: String) {
        tvStatus?.text = message
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            setStatus(getString(R.string.status_listening))
        }

        override fun onBeginningOfSpeech() {
            setStatus(getString(R.string.status_hearing_speech))
        }

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            isListening = false
            updateMicVisualState()
            setStatus(getString(R.string.status_finalizing))
        }

        override fun onError(error: Int) {
            isListening = false
            updateMicVisualState()
            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> getString(R.string.status_mic_permission_needed)
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition"
                SpeechRecognizer.ERROR_NO_MATCH -> getString(R.string.status_no_speech)
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech timed out — tap mic again"
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer busy — try again"
                else -> "Speech error ($error)"
            }
            setStatus(message)
        }

        override fun onResults(results: Bundle?) {
            isListening = false
            updateMicVisualState()
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val bestMatch = matches?.firstOrNull().orEmpty()
            handleRecognizedText(bestMatch)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                setStatus(partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        private const val LOCALE_BN_BD = "bn-BD"
        private const val REPEAT_DELETE_INITIAL_DELAY_MS = 450L
        private const val REPEAT_DELETE_INTERVAL_MS = 65L
    }
}
