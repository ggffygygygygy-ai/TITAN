package com.titan.offline

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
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

        ActivityCompat.requestPermissions(this, arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.ANSWER_PHONE_CALLS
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
            command.contains("дата", ignoreCase = true) || command.contains("число", ignoreCase = true) -> {
                val date = SimpleDateFormat("dd MMMM yyyy", Locale("ru", "RU")).format(Date())
                "Сегодня $date, сэр."
            }
            command.contains("день недели", ignoreCase = true) -> {
                val day = SimpleDateFormat("EEEE", Locale("ru", "RU")).format(Date())
                "Сегодня $day, сэр."
            }
            command.contains("погода", ignoreCase = true) -> {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://yandex.ru/pogoda"))
                startActivity(intent)
                "Открываю погоду, сэр."
            }
            command.contains("батарея", ignoreCase = true) || command.contains("заряд", ignoreCase = true) -> {
                val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                "Батарея $level%, сэр."
            }
            command.contains("привет", ignoreCase = true) -> "Привет, сэр."
            command.contains("фонарик", ignoreCase = true) -> {
                if (command.contains("через", ignoreCase = true)) {
                    "Отложенный фонарик пока в разработке, сэр."
                } else {
                    toggleFlashlight()
                }
            }
            command.contains("настройки", ignoreCase = true) -> {
                startActivity(Intent(Settings.ACTION_SETTINGS))
                "Открываю настройки, сэр."
            }
            command.contains("камера", ignoreCase = true) -> {
                openApp("com.android.camera")
                "Открываю камеру, сэр."
            }
            command.contains("контакты", ignoreCase = true) -> {
                val intent = Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
                startActivity(intent)
                "Открываю контакты, сэр."
            }
            command.contains("смс", ignoreCase = true) || command.contains("сообщения", ignoreCase = true) -> {
                val intent = Intent(Intent.ACTION_MAIN)
                intent.addCategory(Intent.CATEGORY_APP_MESSAGING)
                startActivity(intent)
                "Открываю сообщения, сэр."
            }
            command.contains("запиши", ignoreCase = true) -> {
                val note = command.replace("запиши", "").trim()
                saveNote(note)
                "Записал: $note"
            }
            command.contains("прочитай заметки", ignoreCase = true) -> readNotes()
            command.contains("громкость на максимум", ignoreCase = true) -> {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
                "Громкость на максимум, сэр."
            }
            command.contains("будильник", ignoreCase = true) -> {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, 7)
                    putExtra(AlarmClock.EXTRA_MINUTES, 0)
                    putExtra(AlarmClock.EXTRA_MESSAGE, "Будильник от ТИТАНА")
                }
                startActivity(intent)
                "Поставил будильник на 7 утра, сэр."
            }
            command.contains("напомни через", ignoreCase = true) -> {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, 600)
                    putExtra(AlarmClock.EXTRA_MESSAGE, "Напоминание ТИТАНА")
                }
                startActivity(intent)
                "Напомню через 10 минут, сэр."
            }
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
            command.contains("телеграм", ignoreCase = true) || command.contains("telegram", ignoreCase = true) -> {
                openApp("org.telegram.messenger")
                "Открываю Telegram, сэр."
            }
            command.contains("вконтакте", ignoreCase = true) || command.contains("вк", ignoreCase = true) -> {
                openApp("com.vkontakte.android")
                "Открываю ВКонтакте, сэр."
            }
            command.contains("инстаграм", ignoreCase = true) || command.contains("instagram", ignoreCase = true) -> {
                openApp("com.instagram.android")
                "Открываю Instagram, сэр."
            }
            command.contains("тикток", ignoreCase = true) || command.contains("tiktok", ignoreCase = true) -> {
                openApp("com.zhiliaoapp.musically")
                "Открываю TikTok, сэр."
            }
            command.contains("карты", ignoreCase = true) || command.contains("maps", ignoreCase = true) -> {
                openApp("com.google.android.apps.maps")
                "Открываю карты, сэр."
            }
            command.contains("почта", ignoreCase = true) || command.contains("gmail", ignoreCase = true) -> {
                openApp("com.google.android.gm")
                "Открываю почту, сэр."
            }
            command.contains("календарь", ignoreCase = true) -> {
                openApp("com.google.android.calendar")
                "Открываю календарь, сэр."
            }
            command.contains("фото", ignoreCase = true) || command.contains("галерея", ignoreCase = true) -> {
                openApp("com.google.android.apps.photos")
                "Открываю фото, сэр."
            }
            command.contains("музыка", ignoreCase = true) -> {
                openApp("com.google.android.apps.youtube.music")
                "Открываю музыку, сэр."
            }
            command.contains("плей маркет", ignoreCase = true) || command.contains("маркет", ignoreCase = true) -> {
                openApp("com.android.vending")
                "Открываю Play Market, сэр."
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
            command.contains("пауза", ignoreCase = true) -> {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
                "Пауза, сэр."
            }
            command.contains("играй", ignoreCase = true) -> {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PLAY))
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PLAY))
                "Играю, сэр."
            }
            command.contains("следующий трек", ignoreCase = true) -> {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_NEXT))
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_NEXT))
                "Следующий трек, сэр."
            }
            command.contains("предыдущий трек", ignoreCase = true) -> {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS))
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS))
                "Предыдущий трек, сэр."
            }
            command.contains("позвони", ignoreCase = true) -> {
                val contactName = command.replace("позвони", "").trim()
                if (contactName.isNotEmpty()) {
                    val number = getContactNumber(contactName)
                    if (number != null) {
                        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$number"))
                        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                            startActivity(intent)
                            "Звоню $contactName, сэр."
                        } else {
                            "Нет разрешения на звонки, сэр."
                        }
                    } else {
                        "Контакт $contactName не найден, сэр."
                    }
                } else {
                    "Кому позвонить, сэр?"
                }
            }
            command.contains("сделай скриншот", ignoreCase = true) -> {
                "Скриншот пока в разработке, сэр."
            }
            else -> "Я вас услышал, но пока не знаю, как это выполнить."
        }
        appendMessage("ТИТАН: $response")
        tts.speak(response, TextToSpeech.QUEUE_FLUSH, null, null)
    }

    private fun saveNote(note: String) {
        val file = File(filesDir, "notes.txt")
        file.appendText("$note\n")
    }

    private fun readNotes(): String {
        val file = File(filesDir, "notes.txt")
        return if (file.exists()) {
            val notes = file.readText()
            "Ваши заметки:\n$notes"
        } else {
            "Заметок пока нет, сэр."
        }
    }

    private fun getContactNumber(name: String): String? {
        val contentResolver = contentResolver
        val cursor: Cursor? = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%" + name + "%"),
            null
        )
        if (cursor != null && cursor.moveToFirst()) {
            val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val number = cursor.getString(numberIndex)
            cursor.close()
            return number
        }
        cursor?.close()
        return null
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
