package com.titan.offline

import android.Manifest
import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.animation.ValueAnimator
import android.widget.*
import android.speech.SpeechRecognizer
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.tts.TextToSpeech
import android.media.AudioManager
import android.hardware.camera2.CameraManager
import android.provider.Settings
import android.content.Context
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var status: TextView
    private lateinit var answer: TextView
    private lateinit var button: Button
    private lateinit var orb: OrbView

    private var speech: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var listening = false
    private var ready = false
    private var torchOn = false
    private var awaitingCommand = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(8, 10, 22)
        window.navigationBarColor = Color.rgb(8, 10, 22)

        tts = TextToSpeech(this, this)

        createInterface()
        createSpeechRecognizer()
    }

    private fun createInterface() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.setPadding(24, 30, 24, 24)
        root.setBackgroundColor(Color.rgb(8, 10, 22))

        val title = TextView(this)
        title.text = "T I T A N"
        title.textSize = 30f
        title.setTextColor(Color.CYAN)
        title.gravity = Gravity.CENTER

        val subtitle = TextView(this)
        subtitle.text = "ВАШ ГОЛОСОВОЙ ПОМОЩНИК"
        subtitle.textSize = 11f
        subtitle.setTextColor(Color.LTGRAY)
        subtitle.gravity = Gravity.CENTER

        orb = OrbView(this)

        status = TextView(this)
        status.text = "Система готова"
        status.textSize = 18f
        status.setTextColor(Color.CYAN)
        status.gravity = Gravity.CENTER

        answer = TextView(this)
        answer.text = "Здравствуйте, сэр."
        answer.textSize = 16f
        answer.setTextColor(Color.WHITE)
        answer.gravity = Gravity.CENTER
        answer.setPadding(8, 20, 8, 20)

        button = Button(this)
        button.text = "АКТИВИРОВАТЬ TITAN"
        button.setTextColor(Color.WHITE)
        button.setBackgroundColor(Color.rgb(0, 115, 180))
        button.setOnClickListener {
            startListening()
        }

        val help = TextView(this)
        help.text = "Скажите: «Титан», затем свою команду"
        help.textSize = 13f
        help.setTextColor(Color.GRAY)
        help.gravity = Gravity.CENTER

        root.addView(title)
        root.addView(subtitle)
        root.addView(orb,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 280
            ))
        root.addView(status)
        root.addView(answer)
        root.addView(button)
        root.addView(help)

        setContentView(root)
    }

    private fun createSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Распознавание речи недоступно"
            return
        }

        speech = SpeechRecognizer.createSpeechRecognizer(this)

        speech?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                status.text = "Слушаю вас, сэр..."
                listening = true
            }

            override fun onBeginningOfSpeech() {
                status.text = "Распознаю речь..."
            }

            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                listening = false
                status.text = "Обрабатываю команду..."
            }

            override fun onError(error: Int) {
                listening = false
                status.text = "Ожидаю активации"
                button.text = "ПОПРОБОВАТЬ СНОВА"
            }

            override fun onResults(results: Bundle?) {
                listening = false

                val words = results?.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION
                )

                val text = words?.firstOrNull()?.lowercase(Locale("ru"))
                if (text != null) processCommand(text)
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO), 100
            )
            return
        }

        if (speech == null) createSpeechRecognizer()

        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                "ru-RU"
            )
            intent.putExtra(
                RecognizerIntent.EXTRA_PREFER_OFFLINE,
                true
            )

            button.text = "TITAN СЛУШАЕТ"
            speech?.startListening(intent)
        } catch (e: Exception) {
            status.text = "Не удалось включить микрофон"
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )

        if (requestCode == 100 &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startListening()
        }
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            val language = tts?.setLanguage(Locale("ru", "RU"))
            ready = language != TextToSpeech.LANG_MISSING_DATA &&
                    language != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun speak(text: String) {
        answer.text = text
        status.text = "TITAN отвечает"

        if (ready) {
            tts?.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "titan_answer"
            )
            android.os.Handler(mainLooper).postDelayed({
                if (!isFinishing) {
                    startListening()
                }
            }, 1800)
        } else {
            android.os.Handler(mainLooper).postDelayed({
                if (!isFinishing) startListening()
            }, 2000)
        }
    }

    private fun processCommand(command: String) {
        status.text = "Команда: $command"

        if (command.contains("титан")) {
            val rest = command.replace("титан", "").trim()

            if (rest.isEmpty()) {
                awaitingCommand = true
                speak("Да, сэр")
                return
            }

            executeCommand(rest)
            return
        }

        if (awaitingCommand) {
            awaitingCommand = false
            executeCommand(command)
            return
        }

        executeCommand(command)
    }

    private fun executeCommand(command: String) {
        when {
            command.contains("привет") ->
                speak("Здравствуйте, сэр")

            command.contains("время") ->
                speak("Сейчас " + SimpleDateFormat(
                    "HH:mm", Locale.getDefault()
                ).format(Date()))

            command.contains("дата") ->
                speak("Сегодня " + SimpleDateFormat(
                    "dd MMMM yyyy", Locale("ru")
                ).format(Date()))

            command.contains("заряд") ||
            command.contains("батаре") ->
                speak("Уровень заряда " +
                    getBatteryLevel() + " процентов")

            command.contains("ютуб") ||
            command.contains("youtube") ->
                openApp("com.google.android.youtube", "YouTube")

            command.contains("хром") ||
            command.contains("браузер") ||
            command.contains("интернет") ->
                openApp("com.android.chrome", "браузер")

            command.contpackage com.titan.offline

import android.Manifest
import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.animation.ValueAnimator
import android.widget.*
import android.speech.SpeechRecognizer
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.tts.TextToSpeech
import android.media.AudioManager
import android.hardware.camera2.CameraManager
import android.provider.Settings
import android.content.Context
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var status: TextView
    private lateinit var answer: TextView
    private lateinit var button: Button
    private lateinit var orb: OrbView

    private var speech: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var listening = false
    private var ready = false
    private var torchOn = false
    private var awaitingCommand = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(8, 10, 22)
        window.navigationBarColor = Color.rgb(8, 10, 22)

        tts = TextToSpeech(this, this)

        createInterface()
        createSpeechRecognizer()
    }

    private fun createInterface() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.setPadding(24, 30, 24, 24)
        root.setBackgroundColor(Color.rgb(8, 10, 22))

        val title = TextView(this)
        title.text = "T I T A N"
        title.textSize = 30f
        title.setTextColor(Color.CYAN)
        title.gravity = Gravity.CENTER

        val subtitle = TextView(this)
        subtitle.text = "ВАШ ГОЛОСОВОЙ ПОМОЩНИК"
        subtitle.textSize = 11f
        subtitle.setTextColor(Color.LTGRAY)
        subtitle.gravity = Gravity.CENTER

        orb = OrbView(this)

        status = TextView(this)
        status.text = "Система готова"
        status.textSize = 18f
        status.setTextColor(Color.CYAN)
        status.gravity = Gravity.CENTER

        answer = TextView(this)
        answer.text = "Здравствуйте, сэр."
        answer.textSize = 16f
        answer.setTextColor(Color.WHITE)
        answer.gravity = Gravity.CENTER
        answer.setPadding(8, 20, 8, 20)

        button = Button(this)
        button.text = "АКТИВИРОВАТЬ TITAN"
        button.setTextColor(Color.WHITE)
        button.setBackgroundColor(Color.rgb(0, 115, 180))
        button.setOnClickListener {
            startListening()
        }

        val help = TextView(this)
        help.text = "Скажите: «Титан», затем свою команду"
        help.textSize = 13f
        help.setTextColor(Color.GRAY)
        help.gravity = Gravity.CENTER

        root.addView(title)
        root.addView(subtitle)
        root.addView(orb,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 280
            ))
        root.addView(status)
        root.addView(answer)
        root.addView(button)
        root.addView(help)

        setContentView(root)
    }

    private fun createSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Распознавание речи недоступно"
            return
        }

        speech = SpeechRecognizer.createSpeechRecognizer(this)

        speech?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                status.text = "Слушаю вас, сэр..."
                listening = true
            }

            override fun onBeginningOfSpeech() {
                status.text = "Распознаю речь..."
            }

            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                listening = false
                status.text = "Обрабатываю команду..."
            }

            override fun onError(error: Int) {
                listening = false
                status.text = "Ожидаю активации"
                button.text = "ПОПРОБОВАТЬ СНОВА"
            }

            override fun onResults(results: Bundle?) {
                listening = false

                val words = results?.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION
                )

                val text = words?.firstOrNull()?.lowercase(Locale("ru"))
                if (text != null) processCommand(text)
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO), 100
            )
            return
        }

        if (speech == null) createSpeechRecognizer()

        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                "ru-RU"
            )
            intent.putExtra(
                RecognizerIntent.EXTRA_PREFER_OFFLINE,
                true
            )

            button.text = "TITAN СЛУШАЕТ"
            speech?.startListening(intent)
        } catch (e: Exception) {
            status.text = "Не удалось включить микрофон"
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )

        if (requestCode == 100 &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startListening()
        }
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            val language = tts?.setLanguage(Locale("ru", "RU"))
            ready = language != TextToSpeech.LANG_MISSING_DATA &&
                    language != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }

    private fun speak(text: String) {
        answer.text = text
        status.text = "TITAN отвечает"

        if (ready) {
            tts?.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "titan_answer"
            )
            android.os.Handler(mainLooper).postDelayed({
                if (!isFinishing) {
                    startListening()
                }
            }, 1800)
        } else {
            android.os.Handler(mainLooper).postDelayed({
                if (!isFinishing) startListening()
            }, 2000)
        }
    }

    private fun processCommand(command: String) {
        status.text = "Команда: $command"

        if (command.contains("титан")) {
            val rest = command.replace("титан", "").trim()

            if (rest.isEmpty()) {
                awaitingCommand = true
                speak("Да, сэр")
                return
            }

            executeCommand(rest)
            return
        }

        if (awaitingCommand) {
            awaitingCommand = false
            executeCommand(command)
            return
        }

        executeCommand(command)
    }

    private fun executeCommand(command: String) {
        when {
            command.contains("привет") ->
                speak("Здравствуйте, сэр")

            command.contains("время") ->
                speak("Сейчас " + SimpleDateFormat(
                    "HH:mm", Locale.getDefault()
                ).format(Date()))

            command.contains("дата") ->
                speak("Сегодня " + SimpleDateFormat(
                    "dd MMMM yyyy", Locale("ru")
                ).format(Date()))

            command.contains("заряд") ||
            command.contains("батаре") ->
                speak("Уровень заряда " +
                    getBatteryLevel() + " процентов")

            command.contains("ютуб") ||
            command.contains("youtube") ->
                openApp("com.google.android.youtube", "YouTube")

            command.contains("хром") ||
            command.contains("браузер") ||
            command.contains("интернет") ->
                openApp("com.android.chrome", "браузер")

            command.contains("камер") -> {
                try {
                    startActivity(
                        Intent("android.media.action.IMAGE_CAPTURE")
                    )
                    speak("Открываю камеру")
                } catch (e: Exception) {
                    speak("Не удалось открыть камеру")
                }
            }

            command.contains("калькулятор") ->
                openFirstApp(
                    listOf(
                        "com.miui.calculator",
                        "com.google.android.calculator"
                    ), "калькулятор"
                )

            command.contains("часы") ->
                openApp("com.google.android.deskclock", "часы")

            command.contains("настройки") ->
                openSettings()

            command.contains("вай фай") ||
            command.contains("wi-fi") ->
                openPanel(Settings.Panel.ACTION_WIFI)

            command.contains("блютуз") ||
            command.contains("bluetooth") ->
                openPanel(Settings.Panel.ACTION_BLUETOOTH)

            command.contains("включи фонарик") ||
            command.contains("включить фонарик") ->
                setTorch(true)

            command.contains("выключи фонарик") ||
            command.contains("выключить фонарик") ->
                setTorch(false)

            command.contains("громче") ->
                changeVolume(AudioManager.ADJUST_RAISE)

            command.contains("тише") ->
                changeVolume(AudioManager.ADJUST_LOWER)

            command.contains("помощь") ||
            command.contains("команды") ->
                speak("Я умею открывать приложения, включать фонарик, управлять громкостью и сообщать дату, время и заряд батареи")

            command.contains("стоп") ||
            command.contains("замолчи") -> {
                speech?.cancel()
                tts?.stop()
                status.text = "Ожидаю активации"
                answer.text = "Ожидаю команду, сэр"
            }

            else ->
                speak("Команда пока мне неизвестна, сэр")
        }
    }

    private fun openApp(packageName: String, name: String) {
        try {
            val launch = packageManager.getLaunchIntentForPackage(packageName)
            if (launch != null) {
                startActivity(launch)
                speak("Открываю $name")
            } else {
                speak("$name не найден на устройстве")
            }
        } catch (e: Exception) {
            speak("Не удалось открыть $name")
        }
    }

    private fun openFirstApp(packages: List<String>, name: String) {
        for (pkg in packages) {
            val launch = packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                startActivity(launch)
                speak("Открываю $name")
                return
            }
        }
        speak("$name не найден")
    }

    private fun openSettings() {
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS))
            speak("Открываю настройки")
        } catch (e: Exception) {
            speak("Не удалось открыть настройки")
        }
    }

    private fun openPanel(action: String) {
        try {
            startActivity(Intent(action))
            speak("Открываю панель настроек")
        } catch (e: Exception) {
            openSettings()
        }
    }

    private fun setTorch(enabled: Boolean) {
        if (checkSelfPermission(Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.CAMERA), 101
            )
            speak("Разрешите доступ к камере для управления фонариком")
            return
        }

        try {
            val manager = getSystemService(Context.CAMERA_SERVICE)
                as CameraManager
            val camera = manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }

            if (camera == null) {
                speak("Фонарик недоступен")
                return
            }

            manager.setTorchMode(camera, enabled)
            torchOn = enabled
            speak(if (enabled) "Фонарик включён" else "Фонарик выключен")
        } catch (e: Exception) {
            speak("Не удалось управлять фонариком")
        }
    }

    private fun changeVolume(direction: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE)
            as AudioManager
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            direction,
            AudioManager.FLAG_SHOW_UI
        )
        speak("Громкость изменена")
    }

    private fun getBatteryLevel(): Int {
        val battery = registerReceiver(
            null,
            android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        return battery?.getIntExtra("level", 0) ?: 0
    }

    override fun onDestroy() {
        speech?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    class OrbView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var pulse = 0f

        init {
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 2200
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    pulse = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val x = width / 2f
            val y = height / 2f
            val radius = 65f + pulse * 12f

            paint.shader = RadialGradient(
                x, y, radius * 2.3f,
                intArrayOf(
                    Color.WHITE,
                    Color.CYAN,
                    Color.BLUE,
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )

            canvas.drawCircle(x, y, radius * 2.3f, paint)
            paint.shader = null
            paint.color = Color.CYAN
            canvas.drawCircle(x, y, radius, paint)

            paint.color = Color.WHITE
            canvas.drawCircle(x - 20, y - 20, 1ains("камер") -> {
                try {
                    startActivity(
                        Intent("android.media.action.IMAGE_CAPTURE")
                    )
                    speak("Открываю камеру")
                } catch (e: Exception) {
                    speak("Не удалось открыть камеру")
                }
            }

            command.contains("калькулятор") ->
                openFirstApp(
                    listOf(
                        "com.miui.calculator",
                        "com.google.android.calculator"
                    ), "калькулятор"
                )

            command.contains("часы") ->
                openApp("com.google.android.deskclock", "часы")

            command.contains("настройки") ->
                openSettings()

            command.contains("вай фай") ||
            command.contains("wi-fi") ->
                openPanel(Settings.Panel.ACTION_WIFI)

            command.contains("блютуз") ||
            command.contains("bluetooth") ->
                openPanel(Settings.Panel.ACTION_BLUETOOTH)

            command.contains("включи фонарик") ||
            command.contains("включить фонарик") ->
                setTorch(true)

            command.contains("выключи фонарик") ||
            command.contains("выключить фонарик") ->
                setTorch(false)

            command.contains("громче") ->
                changeVolume(AudioManager.ADJUST_RAISE)

            command.contains("тише") ->
                changeVolume(AudioManager.ADJUST_LOWER)

            command.contains("помощь") ||
            command.contains("команды") ->
                speak("Я умею открывать приложения, включать фонарик, управлять громкостью и сообщать дату, время и заряд батареи")

            command.contains("стоп") ||
            command.contains("замолчи") -> {
                speech?.cancel()
                tts?.stop()
                status.text = "Ожидаю активации"
                answer.text = "Ожидаю команду, сэр"
            }

            else ->
                speak("Команда пока мне неизвестна, сэр")
        }
    }

    private fun openApp(packageName: String, name: String) {
        try {
            val launch = packageManager.getLaunchIntentForPackage(packageName)
            if (launch != null) {
                startActivity(launch)
                speak("Открываю $name")
            } else {
                speak("$name не найден на устройстве")
            }
        } catch (e: Exception) {
            speak("Не удалось открыть $name")
        }
    }

    private fun openFirstApp(packages: List<String>, name: String) {
        for (pkg in packages) {
            val launch = packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                startActivity(launch)
                speak("Открываю $name")
                return
            }
        }
        speak("$name не найден")
    }

    private fun openSettings() {
         {
            startActivity(Intent(Settings.ACTION_SETTINGS))
            speak("Открываю настройки")
        } catch (e: Exception) {
            speak("Не удалось открыть настройки")
        }
    }

    private fun openPanel(action: String) {
        try {
            startActivity(Intent(action))
            speak("Открываю панель настроек")
        } catch (e: Exception) {
