package com.titan.offline

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.core.app.ActivityCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TitanBrain {
    private var isFlashlightOn = false
    private var isFindingPhone = false

    fun openApp(context: Context, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            val playIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=$packageName"))
            playIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(playIntent)
        }
    }

    fun getContactNumber(context: Context, name: String): String? {
        val contentResolver = context.contentResolver
        val searchRoot = if (name.length > 4) name.substring(0, 4) else name
        
        val cursor: Cursor? = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%" + searchRoot + "%"),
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

    fun getMissedCallsInfo(context: Context): String {
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return "Нет разрешения на чтение звонков, сэр."
        }
        val cursor = context.contentResolver.query(
            android.provider.CallLog.Calls.CONTENT_URI,
            arrayOf(android.provider.CallLog.Calls.NUMBER, android.provider.CallLog.Calls.TYPE, android.provider.CallLog.Calls.DATE),
            android.provider.CallLog.Calls.TYPE + " = ?",
            arrayOf(android.provider.CallLog.Calls.MISSED_TYPE.toString()),
            android.provider.CallLog.Calls.DATE + " DESC"
        )
        cursor?.use {
            if (it.moveToFirst()) {
                val number = it.getString(it.getColumnIndexOrThrow(android.provider.CallLog.Calls.NUMBER))
                val name = getContactName(context, number)
                val date = it.getLong(it.getColumnIndexOrThrow(android.provider.CallLog.Calls.DATE))
                val timeAgo = ((System.currentTimeMillis() - date) / 60000).toInt()
                return "Сэр, вам звонил $name $timeAgo минут назад. Перезвонить?"
            }
        }
        return "Пропущенных звонков нет, сэр."
    }

    fun getContactName(context: Context, number: String): String {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val cursor = context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                return it.getString(it.getColumnIndexOrThrow(ContactsContract.PhoneLookup.DISPLAY_NAME))
            }
        }
        return number
    }

    fun toggleFlashlight(context: Context): String {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return try {
            val cameraId = cameraManager.cameraIdList[0]
            isFlashlightOn = !isFlashlightOn
            cameraManager.setTorchMode(cameraId, isFlashlightOn)
            if (isFlashlightOn) "Фонарик включен, сэр." else "Фонарик выключен, сэр."
        } catch (e: Exception) {
            "Ошибка фонарика: ${e.message}"
        }
    }

    fun setAllAlarms(context: Context) {
        val times = listOf(
            Pair(6, 30), Pair(6, 35), Pair(6, 40), Pair(6, 50),
            Pair(7, 0), Pair(7, 10), Pair(7, 20), Pair(7, 25),
            Pair(7, 30), Pair(7, 35)
        )
        for ((hour, minute) in times) {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, "Будильник от ТИТАНА")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun startPhoneFinder(context: Context, tts: TextToSpeech?) {
        isFindingPhone = true
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
        if (!isFlashlightOn) {
            toggleFlashlight(context)
        }
        tts?.speak("Сэр, я здесь! Сэр, я здесь!", TextToSpeech.QUEUE_FLUSH, null, null)
    }

    fun stopPhoneFinder(context: Context, tts: TextToSpeech?) {
        isFindingPhone = false
        tts?.stop()
        if (isFlashlightOn) {
            toggleFlashlight(context)
        }
    }

    fun extractNumbers(text: String): List<Int> {
        val numbers = mutableListOf<Int>()
        val words = text.split(" ")
        for (word in words) {
            val cleanWord = word.replace(Regex("[^0-9]"), "")
            if (cleanWord.isNotEmpty()) {
                numbers.add(cleanWord.toInt())
            }
        }
        return numbers
    }

    fun saveNote(context: Context, note: String) {
        val file = File(context.filesDir, "notes.txt")
        file.appendText("$note\n")
    }

    fun readNotes(context: Context): String {
        val file = File(context.filesDir, "notes.txt")
        return if (file.exists()) {
            val notes = file.readText()
            "Ваши заметки:\n$notes"
        } else {
            "Заметок пока нет, сэр."
        }
    }

    fun processCommand(context: Context, command: String, tts: TextToSpeech?): String {
        val response = when {
            // Утро
            command.contains("доброе утро", ignoreCase = true) -> {
                val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                val dayOfWeek = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
                val isWeekday = (dayOfWeek == Calendar.MONDAY || dayOfWeek == Calendar.TUESDAY || 
                                 dayOfWeek == Calendar.WEDNESDAY || dayOfWeek == Calendar.THURSDAY || 
                                 dayOfWeek == Calendar.FRIDAY)
                
                val lesson = when (dayOfWeek) {
                    Calendar.MONDAY -> "География"
                    Calendar.TUESDAY -> "История"
                    Calendar.WEDNESDAY -> "География"
                    Calendar.THURSDAY -> "Химия"
                    Calendar.FRIDAY -> "Геометрия"
                    else -> "нет уроков"
                }
                
                val scheduleText = if (isWeekday) {
                    "Сегодня рабочий день, сэр. Вам пора в школу. Ваш первый урок — $lesson."
                } else {
                    "Сегодня выходной, сэр. Можно отдохнуть."
                }
                
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                
                "Доброе утро, сэр. Сейчас $time. Батарея $level%. $scheduleText"
            }
            // Вечер
            command.contains("спокойной ночи", ignoreCase = true) -> {
                setAllAlarms(context)
                "Спокойной ночи, сэр. Поставил будильники на утро."
            }
            // Пропущенные
            command.contains("кто звонил", ignoreCase = true) || command.contains("пропущенны", ignoreCase = true) -> {
                getMissedCallsInfo(context)
            }
            // Поиск телефона (гибкий)
            command.contains("потерял телефон", ignoreCase = true) || command.contains("найди телефон", ignoreCase = true) || command.contains("где телефон", ignoreCase = true) -> {
                startPhoneFinder(context, tts)
                "Сэр, я здесь! Сэр, я здесь!"
            }
            command.contains("стоп", ignoreCase = true) || command.contains("остановись", ignoreCase = true) -> {
                if (isFindingPhone) {
                    stopPhoneFinder(context, tts)
                    "Остановил поиск, сэр."
                } else {
                    "Я не ищу телефон, сэр."
                }
            }
            // ДОМОЙ (свернуть всё)
            command.contains("домой", ignoreCase = true) || command.contains("на рабочий стол", ignoreCase = true) || command.contains("сверни", ignoreCase = true) -> {
                val intent = Intent(Intent.ACTION_MAIN)
                intent.addCategory(Intent.CATEGORY_HOME)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                context.startActivity(intent)
                "Возвращаюсь на рабочий стол, сэр."
            }
            // Яркость
            command.contains("яркост", ignoreCase = true) -> {
                if (Settings.System.canWrite(context)) {
                    val currentBrightness = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
                    val maxBrightness = 255
                    val newBrightness = when {
                        command.contains("убавь", ignoreCase = true) || command.contains("меньше", ignoreCase = true) -> (currentBrightness - 50).coerceAtLeast(0)
                        command.contains("прибавь", ignoreCase = true) || command.contains("больше", ignoreCase = true) -> (currentBrightness + 50).coerceAtMost(maxBrightness)
                        command.contains("максимум", ignoreCase = true) -> maxBrightness
                        command.contains("минимум", ignoreCase = true) -> 0
                        else -> currentBrightness
                    }
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, newBrightness)
                    val percent = (newBrightness * 100) / maxBrightness
                    "Яркость изменена на $percent%, сэр."
                } else {
                    "Сэр, дайте разрешение на изменение настроек."
                }
            }
            // Громкость
            command.contains("громкость на максимум", ignoreCase = true) -> {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
                "Громкость на максимум, сэр."
            }
            command.contains("тише", ignoreCase = true) || command.contains("убавь звук", ignoreCase = true) -> {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                "Убавил звук, сэр."
            }
            command.contains("громче", ignoreCase = true) || command.contains("прибавь звук", ignoreCase = true) -> {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                "Прибавил звук, сэр."
            }
            // Погода (через Гугл)
            command.contains("погод", ignoreCase = true) -> {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=погода+Уральск"))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                "Открываю погоду в Уральске, сэр."
            }
            // Время
            command.contains("время", ignoreCase = true) -> {
                val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                "Сейчас $time, сэр."
            }
            // Дата
            command.contains("дата", ignoreCase = true) || command.contains("число", ignoreCase = true) -> {
                val date = SimpleDateFormat("dd MMMM yyyy", Locale("ru", "RU")).format(Date())
                "Сегодня $date, сэр."
            }
            // День недели
            command.contains("день недели", ignoreCase = true) -> {
                val day = SimpleDateFormat("EEEE", Locale("ru", "RU")).format(Date())
                "Сегодня $day, сэр."
            }
            // Общение
            command.contains("как дела", ignoreCase = true) -> "У меня всё отлично, сэр. Готов к работе."
            command.contains("что ты умеешь", ignoreCase = true) -> "Сэр, я уполномочен управлять основными функциями вашего устройства: осуществлять звонки, отправлять сообщения, включать фонарик, регулировать громкость и яркость, открывать приложения и ставить будильники. Также я могу сообщить время, погоду и уровень заряда батареи."
            command.contains("спасибо", ignoreCase = true) -> "Всегда рад помочь, сэр."
            command.contains("кто ты", ignoreCase = true) -> "Я — ТИТАН, ваш личный помощник, сэр."
            command.contains("как тебя зовут", ignoreCase = true) -> "Меня зовут ТИТАН, сэр."
            // Будильник
            command.contains("будильник", ignoreCase = true) -> {
                val numbers = extractNumbers(command)
                if (numbers.isNotEmpty()) {
                    val hour = numbers[0]
                    val minute = if (numbers.size > 1) numbers[1] else 0
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, minute)
                        putExtra(AlarmClock.EXTRA_MESSAGE, "Будильник от ТИТАНА")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    "Поставил будильник на $hour:${String.format("%02d", minute)}, сэр."
                } else {
                    "Сэр, я не расслышал время для будильника."
                }
            }
            // Таймер
            command.contains("таймер", ignoreCase = true) || command.contains("напомни через", ignoreCase = true) -> {
                val numbers = extractNumbers(command)
                if (numbers.isNotEmpty()) {
                    val time = numbers[0]
                    val unit = if (command.contains("секунд", ignoreCase = true)) "секунд" 
                               else if (command.contains("час", ignoreCase = true)) "часов" 
                               else "минут"
                    
                    val seconds = when {
                        command.contains("секунд", ignoreCase = true) -> time
                        command.contains("час", ignoreCase = true) -> time * 3600
                        else -> time * 60
                    }
                    
                    val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                        putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                        putExtra(AlarmClock.EXTRA_MESSAGE, "Таймер ТИТАНА")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    "Поставил таймер на $time $unit, сэр."
                } else {
                    "Сэр, я не расслышал время для таймера."
                }
            }
            // Батарея
            command.contains("батаре", ignoreCase = true) || command.contains("заряд", ignoreCase = true) -> {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                "Батарея $level%, сэр."
            }
            // Привет
            command.contains("привет", ignoreCase = true) -> "Здравствуйте, сэр."
            // Фонарик (гибкий)
            command.contains("фонарик", ignoreCase = true) || command.contains("фонар", ignoreCase = true) -> toggleFlashlight(context)
            // Настройки
            command.contains("настройк", ignoreCase = true) -> {
                val intent = Intent(Settings.ACTION_SETTINGS)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                "Открываю настройки, сэр."
            }
            // Камера (гибкий)
            command.contains("камер", ignoreCase = true) || command.contains("комер", ignoreCase = true) -> {
                val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    "Открываю камеру, сэр."
                } else {
                    openApp(context, "com.android.camera")
                    "Пытаюсь открыть камеру, сэр."
                }
            }
            // Контакты
            command.contains("контакт", ignoreCase = true) -> {
                val intent = Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                "Открываю контакты, сэр."
            }
            // Сообщения
            command.contains("смс", ignoreCase = true) || command.contains("сообщени", ignoreCase = true) -> {
                val intent = Intent(Intent.ACTION_MAIN)
                intent.addCategory(Intent.CATEGORY_APP_MESSAGING)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                "Открываю сообщения, сэр."
            }
            // Заметки
            command.contains("запиши", ignoreCase = true) -> {
                val note = command.replace("запиши", "").trim()
                saveNote(context, note)
                "Записал: $note"
            }
            command.contains("прочитай заметки", ignoreCase = true) -> readNotes(context)
            // Приложения (гибкий поиск)
            command.contains("ютуб", ignoreCase = true) || command.contains("youtube", ignoreCase = true) || command.contains("ю тубе", ignoreCase = true) -> {
                openApp(context, "com.google.android.youtube")
                "Открываю YouTube, сэр."
            }
            command.contains("дипсик", ignoreCase = true) || command.contains("deepseek", ignoreCase = true) -> {
                openApp(context, "com.deepseek.chat")
                "Открываю DeepSeek, сэр."
            }
            command.contains("чат gpt", ignoreCase = true) || command.contains("chatgpt", ignoreCase = true) || command.contains("чат джипити", ignoreCase = true) -> {
                openApp(context, "com.openai.chatgpt")
                "Открываю ChatGPT, сэр."
            }
            command.contains("телеграм", ignoreCase = true) || command.contains("telegram", ignoreCase = true) || command.contains("телега", ignoreCase = true) -> {
                openApp(context, "org.telegram.messenger")
                "Открываю Telegram, сэр."
            }
            command.contains("вконтакте", ignoreCase = true) || command.contains("вк", ignoreCase = true) -> {
                openApp(context, "com.vkontakte.android")
                "Открываю ВКонтакте, сэр."
            }
            command.contains("инстаграм", ignoreCase = true) || command.contains("instagram", ignoreCase = true) || command.contains("инста", ignoreCase = true) -> {
                openApp(context, "com.instagram.android")
                "Открываю Instagram, сэр."
            }
            command.contains("тикток", ignoreCase = true) || command.contains("tiktok", ignoreCase = true) -> {
                openApp(context, "com.zhiliaoapp.musically")
                "Открываю TikTok, сэр."
            }
            command.contains("карт", ignoreCase = true) || command.contains("maps", ignoreCase = true) -> {
                openApp(context, "com.google.android.apps.maps")
                "Открываю карты, сэр."
            }
            command.contains("почт", ignoreCase = true) || command.contains("gmail", ignoreCase = true) -> {
                openApp(context, "com.google.android.gm")
                "Открываю почту, сэр."
            }
            command.contains("календар", ignoreCase = true) -> {
                openApp(context, "com.google.android.calendar")
                "Открываю календарь, сэр."
            }
            command.contains("фото", ignoreCase = true) || command.contains("галере", ignoreCase = true) -> {
                openApp(context, "com.google.android.apps.photos")
                "Открываю фото, сэр."
            }
            command.contains("музык", ignoreCase = true) -> {
                openApp(context, "com.google.android.apps.youtube.music")
                "Открываю музыку, сэр."
            }
            command.contains("плей маркет", ignoreCase = true) || command.contains("маркет", ignoreCase = true) -> {
                openApp(context, "com.android.vending")
                "Открываю Play Market, сэр."
            }
            // Музыка
            command.contains("пауза", ignoreCase = true) -> {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
                "Пауза, сэр."
            }
            command.contains("играй", ignoreCase = true) -> {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PLAY))
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PLAY))
                "Играю, сэр."
            }
            command.contains("следующий трек", ignoreCase = true) -> {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_NEXT))
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_NEXT))
                "Следующий трек, сэр."
            }
            command.contains("предыдущий трек", ignoreCase = true) -> {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS))
                audioManager.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS))
                "Предыдущий трек, сэр."
            }
            // Звонки
            command.contains("позвони", ignoreCase = true) -> {
                val contactName = command.replace("позвони", "").trim()
                if (contactName.isNotEmpty()) {
                    val number = getContactNumber(context, contactName)
                    if (number != null) {
                        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$number"))
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                            context.startActivity(intent)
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
            else -> "Я вас услышал, но пока не знаю, как это выполнить."
        }
        tts?.speak(response, TextToSpeech.QUEUE_FLUSH, null, null)
        return response
    }
}
