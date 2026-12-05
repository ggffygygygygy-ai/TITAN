package com.titan.offline

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity(), RecognitionListener {
    private lateinit var statusText: TextView
    private var speechService: SpeechService? = null
    private var model: Model? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        val startButton: Button = findViewById(R.id.startButton)

        // Копируем модель из assets во внутреннюю память (если еще не скопирована)
        val modelDir = File(filesDir, "vosk-model-small-ru-0.22")
        if (!modelDir.exists()) {
            statusText.text = "ПОДГОТОВКА МОДЕЛИ..."
            copyAssets("vosk-model-small-ru-0.22", modelDir)
        }

        startButton.setOnClickListener {
            startListening()
        }
    }

    private fun startListening() {
        try {
            statusText.text = "ЗАГРУЗКА..."
            if (model == null) {
                model = Model(File(filesDir, "vosk-model-small-ru-0.22").absolutePath)
            }
            val recognizer = Recognizer(model, 16000.0f)
            speechService = SpeechService(recognizer, 16000.0f)
            speechService?.startListening(this)
            statusText.text = "СЛУШАЮ (VOSK)..."
        } catch (e: Exception) {
            statusText.text = "ОШИБКА: ${e.message}"
        }
    }

    override fun onResult(hypothesis: String?) {
        runOnUiThread {
            statusText.text = "УСЛЫШАЛ: $hypothesis"
        }
    }

    override fun onFinalResult(hypothesis: String?) {}
    override fun onPartialResult(hypothesis: String?) {}
    override fun onError(exception: Exception?) {
        runOnUiThread { statusText.text = "ОШИБКА VOSK: ${exception?.message}" }
    }
    override fun onTimeout() {}

    // Функция копирования файлов модели из assets
    private fun copyAssets(path: String, dest: File) {
        val assets = assets.list(path) ?: return
        dest.mkdirs()
        for (asset in assets) {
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
