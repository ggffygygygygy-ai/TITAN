package com.titan.offline

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), RecognitionListener {
    private lateinit var chatLog: TextView
    private lateinit var inputText: EditText
    private lateinit var tts: TextToSpeech
    private var speechService: SpeechService? = null
    private var model: Model? = null
    private var isFlashlightOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        chatLog = findViewById(R.id.chatLog)
        inputText = findViewById(R.id.inputText)
        val sendButton: Button = findViewById(R.id.sendButton)
        val micButton: Button = findViewById(R.id.micButton)

        // Запрос разрешений при старте
        ActivityCompat.requestPermissions(this, arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE
        ), 1)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts.language = Locale("ru", "RU")
            }
        }

        sendButton.setOnClickListener {
            val command = inputText.text.toString().trim()
            if (command.isNotEmpty()) {
                processCommand(command)
                inputText.text.clear()
            }
        }

        micButton.setOnClickListener {
            startListening()
        }
    }

    private fun processCommand(command: String) {
        appendMessage("Вы: $command")
        val response = when {
            command.contains("время", ignoreCase = true) -> {
                val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                "Сейчас $time, сэр."
            }
            command.contains("привет", ignoreCase = true) -> "Привет, сэр."
            command.contains("фонарик", ignoreCase = true) -> toggleFlashlight()
            command.contains("ютуб", ignoreCase = true) || command.contains("youtube", ignoreCase = true) -> {
                openApp("com.google.android.youtube")
                "Открываю YouTube, сэр."
            }
            command.contains("дипсик", ignoreCase = true) || command.contains("deepseek", ignoreCase = true) -> {
                openApp("com.deepseek.chat")
                "Открываю DeepSeek, сэр."
            }
            command.contains("чат gpt", ignoreCase = true) || command.contains("chatgpt", ignoreCase = true) -> {
                openApp("com.openai.chatgpt")
                "Открываю ChatGPT, сэр."
            }
            command.contains("тише", ignoreCase = true) || command.contains("убавь звук", ignoreCase = true) -> {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                "Убавил звук, сэр."
            }
            command.contains("громче", ignoreCase = true) || command.contains("прибавь звук", ignoreCase = true) -> {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                "Прибавил звук, сэр."
            }
            command.contains("позвони", ignoreCase = true) -> {
                val number = command.replace("позвони", "").trim()
                if (number.isNotEmpty()) {
                    val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$number"))
                    if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                        startActivity(intent)
                        "Звоню $number, сэр."
                    } else {
                        "Нет разрешения на звонки, сэр."
                    }
                } else {
                    "Кому позвонить, сэр?"
                }
            }
            else -> "Я вас услышал, но пока не знаю, как это выполнить."
        }
        appendMessage("ТИТАН: $response")
        tts.speak(response, TextToSpeech.QUEUE_FLUSH, null, null)
    }

    private fun toggleFlashlight(): String {
        val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return try {
            val cameraId = cameraManager.cameraIdList[0]
            isFlashlightOn = !isFlashlightOn
            cameraManager.setTorchMode(cameraId, isFlashlightOn)
            if (isFlashlightOn) "Фонарик включен, сэр." else "Фонарик выключен, сэр."
        } catch (e: Exception) {
            "Ошибка фонарика: ${e.message}"
        }
    }

    private fun openApp(packageName: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            startActivity(intent)
        } else {
            appendMessage("ТИТАН: Приложение не найдено на телефоне.")
        }
    }

    private fun appendMessage(message: String) {
        chatLog.append("$message\n")
    }

    private fun startListening() {
        try {
            // Освобождаем микрофон перед новым запуском
            speechService?.stop()
            speechService = null

            if (model == null) {
                val modelDir = File(filesDir, "vosk-model-small-ru-0.22")
                if (!modelDir.exists()) {
                    appendMessage("ТИТАН: Модель не найдена.")
                    return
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
                processCommand(hypothesis)
            }
        }
    }
    override fun onFinalResult(hypothesis: String?) {}
    override fun onPartialResult(hypothesis: String?) {}
    override fun onError(exception: Exception?) {
        runOnUiThread { appendMessage("ТИТАН: Ошибка Vosk - ${exception?.message}") }
    }
    override fun onTimeout() {}
}
