package com.jarvisai

import android.Manifest
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var onSpeechText: ((String) -> Unit)? = null
    private var onSpeechState: ((String) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { onSpeechState?.invoke("Слушаю вас…") }
                override fun onBeginningOfSpeech() { onSpeechState?.invoke("Распознаю речь…") }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { onSpeechState?.invoke("Обрабатываю…") }
                override fun onError(error: Int) { onSpeechState?.invoke("Не удалось распознать. Попробуйте ещё раз.") }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    onSpeechText?.invoke(text)
                    onSpeechState?.invoke(if (text.isBlank()) "Готов к команде" else "Команда получена")
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        setContent { JarvisScreen() }
    }

    @Composable
    private fun JarvisScreen() {
        var status by remember { mutableStateOf("Система готова") }
        var recognized by remember { mutableStateOf("Нажмите на микрофон и произнесите команду") }
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) startListening() else status = "Для голосового ввода нужен доступ к микрофону"
        }
        val cameraPermissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) setTorch(true) { result ->
                status = result
                tts?.speak(result, TextToSpeech.QUEUE_FLUSH, null, "jarvis_torch")
            } else {
                status = "Для фонарика нужен доступ к камере"
            }
        }

        onSpeechText = { phrase ->
            recognized = if (phrase.isBlank()) "Речь не распознана" else phrase
            val command = phrase.lowercase(Locale.ROOT)
            when {
                command.contains("фонар") && (command.contains("включ") || command.contains("зажг")) -> {
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        setTorch(true) { result ->
                            status = result
                            tts?.speak(result, TextToSpeech.QUEUE_FLUSH, null, "jarvis_torch")
                        }
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
                command.contains("фонар") && command.contains("выключ") -> {
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        setTorch(false) { result ->
                            status = result
                            tts?.speak(result, TextToSpeech.QUEUE_FLUSH, null, "jarvis_torch")
                        }
                    } else {
                        status = "Фонарик уже выключен"
                    }
                }
                command.contains("который час") || command.contains("сколько времени") || command.contains("время") -> {
                    val currentTime = SimpleDateFormat("HH:mm", Locale("ru", "RU")).format(Date())
                    status = "Текущее время: $currentTime"
                    tts?.speak("Сейчас $currentTime", TextToSpeech.QUEUE_FLUSH, null, "jarvis_time")
                }
                (command.contains("открой") || command.contains("запусти") || command.contains("включи") || command.contains("открывай")) && (command.contains("youtube") || command.contains("ютуб")) -> {
                    val youtubeIntent = packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                    if (youtubeIntent != null) {
                        startActivity(youtubeIntent)
                        status = "Открываю YouTube"
                        tts?.speak("Открываю YouTube", TextToSpeech.QUEUE_FLUSH, null, "jarvis_open")
                    } else {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")))
                        status = "Открываю YouTube в браузере"
                        tts?.speak("Открываю YouTube", TextToSpeech.QUEUE_FLUSH, null, "jarvis_open")
                    }
                }
                (command.contains("открой") || command.contains("запусти") || command.contains("перейди")) && command.contains("настройк") -> {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                    status = "Открываю настройки"
                    tts?.speak("Открываю настройки", TextToSpeech.QUEUE_FLUSH, null, "jarvis_open")
                }
                command.contains("громк") && (command.contains("увелич") || command.contains("выше") || command.contains("прибав")) -> {
                    val audio = getSystemService(AUDIO_SERVICE) as AudioManager
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    status = "Увеличиваю громкость"
                    tts?.speak("Громкость увеличена", TextToSpeech.QUEUE_FLUSH, null, "jarvis_volume")
                }
                command.contains("громк") && (command.contains("уменьш") || command.contains("ниже") || command.contains("убав")) -> {
                    val audio = getSystemService(AUDIO_SERVICE) as AudioManager
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    status = "Уменьшаю громкость"
                    tts?.speak("Громкость уменьшена", TextToSpeech.QUEUE_FLUSH, null, "jarvis_volume")
                }
                phrase.isNotBlank() -> {
                    status = "Команда пока не поддерживается"
                    tts?.speak("Я услышал: $phrase. Эта команда пока не настроена.", TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
                }
            }
        }
        onSpeechState = { status = it }

        MaterialTheme {
            Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF030914)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color(0xFF07182B), Color(0xFF020711))))
                        .padding(horizontal = 22.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("JARVIS AI", color = Color(0xFF9BEAFF), fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 5.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("ПЕРСОНАЛЬНЫЙ ГОЛОСОВОЙ ПОМОЩНИК", color = Color(0xFF548DAA), fontSize = 10.sp, letterSpacing = 2.sp)
                    Spacer(Modifier.height(34.dp))
                    Box(
                        modifier = Modifier
                            .size(244.dp)
                            .shadow(24.dp, CircleShape)
                            .border(2.dp, Color(0xFF36CFFF), CircleShape)
                            .background(Color(0xFF071D31), CircleShape)
                            .clickable {
                                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    startListening()
                                } else {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(202.dp).border(1.dp, Color(0x8854DFFF), CircleShape), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(150.dp).background(Brush.radialGradient(listOf(Color(0xFF1D9FCB), Color(0xFF07304B), Color(0xFF061323))), CircleShape), contentAlignment = Alignment.Center) {
                                Text("J", color = Color(0xFFB9F4FF), fontSize = 78.sp, fontWeight = FontWeight.Light)
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(status.uppercase(), color = Color(0xFF66DFFF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(recognized, color = Color(0xFFB9D7E8), fontSize = 14.sp, textAlign = TextAlign.Center, minLines = 2)
                    Spacer(Modifier.height(28.dp))
                    Text("БЫСТРЫЕ КОМАНДЫ", color = Color(0xFF548DAA), fontSize = 11.sp, letterSpacing = 2.sp)
                    Spacer(Modifier.height(12.dp))
                    val commands = listOf("Включи фонарик", "Открой приложение", "Увеличь громкость", "Покажи маршрут")
                    commands.chunked(2).forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            line.forEach { command ->
                                Box(
                                    Modifier.weight(1f).padding(vertical = 5.dp)
                                        .border(1.dp, Color(0xFF174B68), RoundedCornerShape(12.dp))
                                        .background(Color(0xFF091A2A), RoundedCornerShape(12.dp))
                                        .padding(13.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(command, color = Color(0xFF9BCFE4), fontSize = 12.sp, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text("МИКРОФОН АКТИВИРУЕТСЯ ПО НАЖАТИЮ", color = Color(0xFF456B80), fontSize = 9.sp, letterSpacing = 1.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }

    private fun setTorch(enabled: Boolean, onResult: (String) -> Unit) {
        try {
            val cameraManager = getSystemService(CameraManager::class.java)
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId == null) {
                onResult("На этом устройстве не найден фонарик")
                return
            }
            cameraManager.setTorchMode(cameraId, enabled)
            onResult(if (enabled) "Фонарик включён" else "Фонарик выключен")
        } catch (e: Exception) {
            onResult("Не удалось управлять фонариком: ${e.localizedMessage ?: "ошибка"}")
        }
    }

    private fun startListening() {
        val recognizer = speechRecognizer ?: run {
            Toast.makeText(this, "Распознавание речи недоступно на устройстве", Toast.LENGTH_LONG).show()
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Скажите команду для JARVIS")
        }
        recognizer.startListening(intent)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale("ru", "RU")
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
