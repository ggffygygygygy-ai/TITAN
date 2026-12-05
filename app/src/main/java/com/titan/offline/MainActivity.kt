package com.titan.offline
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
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
            command.contains("фонарик", ignoreCase = true) -> "Фонарик (пока в разработке)."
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
            else -> "Я вас услышал, но пока не знаю, как это выполнить."
        }
        appendMessage("ТИТАН: $response")
        tts.speak(response, TextToSpeech.QUEUE_FLUSH, null, null)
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
