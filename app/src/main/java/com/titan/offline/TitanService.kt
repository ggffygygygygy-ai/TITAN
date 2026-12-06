package com.titan.offline

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale

class TitanService : Service(), RecognitionListener {
    private var speechService: SpeechService? = null
    private var model: Model? = null
    private var tts: TextToSpeech? = null
    private var isAwaitingCommand = false
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    
    private var isMorningAlertDone = false
    private var isNightAlarmDone = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        acquireWakeLock()
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ru", "RU")
            }
        }
        startTimeCheck()
        scheduleWatchdog()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = createNotification()
        startForeground(1, notification)
        startListening()
        return START_STICKY
    }

    private fun scheduleWatchdog() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, TitanService::class.java)
        val pendingIntent = PendingIntent.getService(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + 15 * 60 * 1000,
            15 * 60 * 1000,
            pendingIntent
        )
    }

    private fun startTimeCheck() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                checkTimeScenarios()
                handler.postDelayed(this, 60000)
            }
        }, 1000)
    }

    private fun checkTimeScenarios() {
        val calendar = Calendar.getInstance()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        
        val isTodayWeekday = (dayOfWeek == Calendar.MONDAY || dayOfWeek == Calendar.TUESDAY || 
                              dayOfWeek == Calendar.WEDNESDAY || dayOfWeek == Calendar.THURSDAY || 
                              dayOfWeek == Calendar.FRIDAY)
        
        val isTomorrowWeekday = (dayOfWeek == Calendar.SUNDAY || dayOfWeek == Calendar.MONDAY || 
                                 dayOfWeek == Calendar.TUESDAY || dayOfWeek == Calendar.WEDNESDAY || 
                                 dayOfWeek == Calendar.THURSDAY)

        if (isTodayWeekday && hour == 6 && minute == 30 && !isMorningAlertDone) {
            isMorningAlertDone = true
            val lesson = when (dayOfWeek) {
                Calendar.MONDAY -> "География"
                Calendar.TUESDAY -> "История"
                Calendar.WEDNESDAY -> "География"
                Calendar.THURSDAY -> "Химия"
                Calendar.FRIDAY -> "Геометрия"
                else -> "нет уроков"
            }
            val audioManager = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
            audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC), 0)
            
            tts?.speak("Сэр, просыпайтесь! У вас школа. Первый урок — $lesson. Вставайте!", TextToSpeech.QUEUE_FLUSH, null, null)
        }

        if (hour == 7 && minute == 0) {
            isMorningAlertDone = false
        }

        if (hour == 1 && minute == 0 && isTomorrowWeekday && !isNightAlarmDone) {
            isNightAlarmDone = true
            TitanBrain.setAllAlarms(this)
            tts?.speak("Спокойной ночи, сэр. Поставил будильники на утро.", TextToSpeech.QUEUE_FLUSH, null, null)
        }

        if (hour == 2 && minute == 0) {
            isNightAlarmDone = false
        }
    }

    private fun startListening() {
        Thread {
            try {
                if (model == null) {
                    val modelDir = File(filesDir, "vosk-model-small-ru-0.22")
                    if (!modelDir.exists()) {
                        copyAssets("vosk-model-small-ru-0.22", modelDir)
                    }
                    model = Model(modelDir.absolutePath)
                }
                val recognizer = Recognizer(model, 16000.0f)
                speechService = SpeechService(recognizer, 16000.0f)
                speechService?.startListening(this)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()
    }

    override fun onResult(hypothesis: String?) {
        val text = hypothesis ?: return
        if (isAwaitingCommand) {
            isAwaitingCommand = false
            TitanBrain.processCommand(this, text, tts)
        } else {
            if (text.contains("титан", ignoreCase = true)) {
                isAwaitingCommand = true
                tts?.speak("Да, сэр", TextToSpeech.QUEUE_FLUSH, null, null)
            }
        }
    }

    override fun onFinalResult(hypothesis: String?) {}
    override fun onPartialResult(hypothesis: String?) {}
    override fun onError(exception: Exception?) {}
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

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel("TITAN_CHANNEL", "ТИТАН Служба", NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, "TITAN_CHANNEL")
                .setContentTitle("ТИТАН активирован")
                .setContentText("Слушаю фоновый режим...")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .build()
        } else {
            Notification.Builder(this)
                .setContentTitle("ТИТАН активирован")
                .setContentText("Слушаю фоновый режим...")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .build()
        }
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TITAN::WakeLock")
        wakeLock?.acquire()
    }

    override fun onDestroy() {
        speechService?.stop()
        speechService = null
        tts?.shutdown()
        wakeLock?.release()
        handler.removeCallbacksAndMessages(null)
        
        val restartIntent = Intent(this, TitanService::class.java)
        val pendingIntent = PendingIntent.getService(
            this, 1, restartIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.set(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + 5000,
            pendingIntent
        )
        
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
