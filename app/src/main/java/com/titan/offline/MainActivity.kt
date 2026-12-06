package com.titan.offline

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.app.ActivityCompat
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class MainActivity : Activity(), RecognitionListener {
    private lateinit var chatLog: TextView
    private lateinit var inputText: EditText
    private lateinit var tts: TextToSpeech
    private var speechService: SpeechService? = null
    private var model: Model? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        chatLog = findViewById(R.id.chatLog)
        inputText = findViewById(R.id.inputText)
        val sendButton: Button = findViewById(R.id.sendButton)
        val micButton: Button = findViewById(R.id.micButton)
        val startServiceButton: Button = findViewById(R.id.startServiceButton)
        val stopServiceButton: Button = findViewById(R.id.stopServiceButton)

        val permissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.MODIFY_AUDIO_SETTINGS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        ActivityCompat.requestPermissions(this, permissions.toTypedArray(), 1)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts.language = Locale("ru", "RU")
            }
        }

        sendButton.setOnClickListener {
            val command = inputText.text.toString().trim()
            if (command.isNotEmpty()) {
                val response = TitanBrain.processCommand(this, command, tts)
                appendMessage("Вы: $command")
                appendMessage("ТИТАН: $response")
                inputText.text.clear()
            }
        }

        micButton.setOnClickListener {
            startListening()
        }

        startServiceButton.setOnClickListener {
            val intent = Intent(this, TitanService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            appendMessage("ТИТАН: Фоновый режим запущен.")
        }

        stopServiceButton.setOnClickListener {
            stopService(Intent(this, TitanService::class.java))
            appendMessage("ТИТАН: Фоновый режим остановлен.")
        }
    }

    private fun appendMessage(message: String) {
        chatLog.append("$message\n")
    }

    private fun startListening() {
        try {
            speechService?.stop()
            speechService = null

            if (model == null) {
                val modelDir = File(filesDir, "vosk-model-small-ru-0.22")
                if (!modelDir.exists()) {
                    appendMessage("ТИТАН: Подготовка модели...")
                    copyAssets("vosk-model-small-ru-0.22", modelDir)
                }
                model = Model(modelDir.absolutePath)
            }
            val recognizer = Recognizer(model, 16000.0f)
            speechService = SpeechService(recognizer, 16000.0f)
            speechService?.startListening(this)
            appendMessage("ТИТАН: Слушаю...")
        } catch (e: Exception) {
            appendMessage("ТИТАН: Ошибка - ${e.message}")
        }
    }

    override fun onResult(hypothesis: String?) {
        runOnUiThread {
            if (!hypothesis.isNullOrEmpty()) {
                val response = TitanBrain.processCommand(this, hypothesis, tts)
                appendMessage("Вы: $hypothesis")
                appendMessage("ТИТАН: $response")
            }
        }
    }

    override fun onFinalResult(hypothesis: String?) {}
    override fun onPartialResult(hypothesis: String?) {}
    override fun onError(exception: Exception?) {
        runOnUiThread { appendMessage("ТИТАН: Ошибка Vosk - ${exception?.message}") }
    }
    override fun onTimeout() {}

    private fun copyAssets(path: String, dest: File) {
        val assetsList = assets.list(path) ?: return
        dest.mkdirs()
        for (asset in assetsList) {
            val src = "$path/$asset"
            val destFile = File(dest, asset)
            if (assets.list(src)?.isNotEmpty() == true) {
                copyAssets(src, destFile)
            } else {
                assets.open(src).use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
    }
}
