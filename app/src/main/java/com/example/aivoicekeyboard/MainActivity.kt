package com.example.aivoicekeyboard

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText

class MainActivity : AppCompatActivity() {

    private lateinit var etApiKey: TextInputEditText
    private lateinit var tvKeyStatus: TextView
    private lateinit var tvPermissionStatus: TextView
    private lateinit var tvImeStatus: TextView

    private val requestAudioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            updatePermissionStatus()
            val message = if (isGranted) {
                getString(R.string.toast_permission_granted)
            } else {
                getString(R.string.toast_permission_denied)
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etApiKey = findViewById(R.id.etApiKey)
        tvKeyStatus = findViewById(R.id.tvKeyStatus)
        tvPermissionStatus = findViewById(R.id.tvPermissionStatus)
        tvImeStatus = findViewById(R.id.tvImeStatus)

        val btnSaveKey: MaterialButton = findViewById(R.id.btnSaveKey)
        val btnClearKey: MaterialButton = findViewById(R.id.btnClearKey)
        val btnRequestPermission: MaterialButton = findViewById(R.id.btnRequestPermission)
        val btnOpenImeSettings: MaterialButton = findViewById(R.id.btnOpenImeSettings)
        val btnChooseKeyboard: MaterialButton = findViewById(R.id.btnChooseKeyboard)

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedKey = prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty()
        etApiKey.setText(savedKey)
        updateKeyStatus(savedKey)

        btnSaveKey.setOnClickListener {
            val apiKey = etApiKey.text?.toString()?.trim().orEmpty()
            prefs.edit().putString(KEY_GEMINI_API_KEY, apiKey).apply()
            updateKeyStatus(apiKey)
            Toast.makeText(
                this,
                if (apiKey.isNotEmpty()) getString(R.string.toast_key_saved) else getString(R.string.toast_key_cleared),
                Toast.LENGTH_SHORT
            ).show()
        }

        btnClearKey.setOnClickListener {
            etApiKey.setText("")
            prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
            updateKeyStatus("")
            Toast.makeText(this, getString(R.string.toast_key_cleared), Toast.LENGTH_SHORT).show()
        }

        btnRequestPermission.setOnClickListener {
            if (hasRecordAudioPermission()) {
                Toast.makeText(this, getString(R.string.toast_permission_already_granted), Toast.LENGTH_SHORT).show()
            } else {
                requestAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        btnOpenImeSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        btnChooseKeyboard.setOnClickListener {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStatus()
        updateImeStatus()
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun updateKeyStatus(key: String) {
        if (key.isNotBlank()) {
            tvKeyStatus.text = getString(R.string.status_key_saved)
            tvKeyStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
        } else {
            tvKeyStatus.text = getString(R.string.status_key_missing)
            tvKeyStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        }
    }

    private fun updatePermissionStatus() {
        if (hasRecordAudioPermission()) {
            tvPermissionStatus.text = getString(R.string.status_mic_granted)
            tvPermissionStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
        } else {
            tvPermissionStatus.text = getString(R.string.status_mic_missing)
            tvPermissionStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
        }
    }

    private fun updateImeStatus() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val isEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        if (isEnabled) {
            tvImeStatus.text = getString(R.string.status_ime_enabled)
            tvImeStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
        } else {
            tvImeStatus.text = getString(R.string.status_ime_disabled)
            tvImeStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
        }
    }

    companion object {
        const val PREFS_NAME = "AIKeyboardPrefs"
        const val KEY_GEMINI_API_KEY = "GEMINI_API_KEY"
    }
}
