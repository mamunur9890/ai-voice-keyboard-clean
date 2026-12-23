package com.example.aivoicekeyboard

import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import android.widget.Button
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AIVoiceKeyboardService : InputMethodService() {
    private var recognizer: SpeechRecognizer? = null
    private var mode = "REFINE"
    private lateinit var tvStatus: TextView
    private val scope = CoroutineScope(Dispatchers.Main)

    override fun onCreateInputView(): View {
        val view = layoutInflater.inflate(R.layout.keyboard_view, null)
        tvStatus = view.findViewById(R.id.tvStatus)

        view.findViewById<Button>(R.id.btnModeNormal).setOnClickListener { mode = "NORMAL"; tvStatus.text = "মোড: সাধারণ" }
        view.findViewById<Button>(R.id.btnModeRefine).setOnClickListener { mode = "REFINE"; tvStatus.text = "মোড: রিফাইন" }
        view.findViewById<Button>(R.id.btnModeTranslate).setOnClickListener { mode = "TRANSLATE"; tvStatus.text = "মোড: বাংলা→EN" }
        view.findViewById<Button>(R.id.btnBackspace).setOnClickListener { currentInputConnection?.deleteSurroundingText(1, 0) }
        view.findViewById<Button>(R.id.btnMic).setOnClickListener { startVoice() }

        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { tvStatus.text = "শুনছি..." }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { tvStatus.text = "প্রসেস হচ্ছে..." }
                override fun onError(error: Int) { tvStatus.text = "আবার চেষ্টা করুন" }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                    if (mode == "NORMAL") {
                        currentInputConnection?.commitText("$spoken ", 1)
                        tvStatus.text = "লেখা হয়েছে"
                    } else {
                        val key = getSharedPreferences("AIKeyboardPrefs", Context.MODE_PRIVATE).getString("GEMINI_API_KEY", "") ?: ""
                        scope.launch {
                            val out = GeminiHelper.processText(key, spoken, mode)
                            currentInputConnection?.commitText("$out ", 1)
                            tvStatus.text = "সম্পন্ন"
                        }
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        return view
    }

    private fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
        }
        recognizer?.startListening(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        recognizer?.destroy()
    }
}
