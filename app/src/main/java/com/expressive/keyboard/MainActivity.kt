package com.expressive.keyboard

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = AppearancePreferences(this)
        val files = LocalFiles(applicationContext)
        setContent {
            var settings by remember { mutableStateOf(preferences.settings(), neverEqualPolicy()) }
            var editing by remember { mutableStateOf<Option?>(null) }
            var revision by remember { mutableIntStateOf(0) }
            var busy by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val pickers = Document.entries.associateWith { action ->
                rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                    val uri = result.data?.data
                    if (result.resultCode == RESULT_OK && uri != null && !busy) {
                        busy = true
                        scope.launch {
                            try {
                                val values = withContext(Dispatchers.IO) {
                                    when (action) {
                                        Document.OPEN -> files.importTheme(uri)
                                        Document.SAVE -> { files.exportTheme(uri, preferences.snapshot()); null }
                                        Document.PHOTO -> { files.importBackground(uri); null }
                                    }
                                }
                                if (values != null) {
                                    preferences.applyTheme(values)
                                    settings = preferences.settings()
                                }
                                if (action == Document.PHOTO) revision++
                                message("Готово")
                            } catch (e: java.util.concurrent.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                message("Проверьте формат файла и выберите локальную память телефона")
                            } finally {
                                busy = false
                            }
                        }
                    }
                }
            }
            fun pick(action: Document) {
                try { pickers.getValue(action).launch(action.intent()) }
                catch (_: android.content.ActivityNotFoundException) { message("Системный выбор файлов недоступен") }
            }
            ExpressiveTheme(settings, appUi = true) {
                Surface(Modifier.fillMaxSize()) {
                    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
                        val wide = maxWidth > maxHeight
                        val preview: @Composable () -> Unit = {
                            var ru by remember { mutableStateOf(true) }
                            var page by remember { mutableIntStateOf(0) }
                            var shift by remember { mutableStateOf(ShiftState.OFF) }
                            var emoji by remember { mutableStateOf(false) }
                            // The preview has no editor or text model. Only its display mode changes.
                            ExpressiveTheme(settings) {
                                OfflineKeyboard(settings, ru, shift, page, false, false, emoji, emptyList(),
                                    EditorInfo.IME_ACTION_NONE, true, { key, _ ->
                                        when (key.type) {
                                            KeyType.GLOBE -> ru = !ru
                                            KeyType.SHIFT -> shift = if (shift == ShiftState.OFF) ShiftState.SINGLE else ShiftState.OFF
                                            KeyType.MODE_SYMBOLS -> page = if (page == 0) 1 else 0
                                            KeyType.SYMBOLS_PAGE -> page = if (page == 1) 2 else 1
                                            KeyType.STICKERS -> emoji = !emoji
                                            else -> Unit
                                        }
                                    }, {}, {}, {}, {}, sample = true, photoRevision = revision)
                            }
                        }
                        val controls: @Composable () -> Unit = {
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
                                Text("Expressive Offline", style = MaterialTheme.typography.headlineSmall)
                                Row {
                                    TextButton(onClick = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }) {
                                        Text("Включить")
                                    }
                                    TextButton(onClick = { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }) {
                                        Text("Выбрать клавиатуру")
                                    }
                                }
                                Row {
                                    TextButton(enabled = !busy, onClick = { pick(Document.PHOTO) }) { Text("Выбрать фон") }
                                    TextButton(enabled = !busy, onClick = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { files.removeBackground() }
                                            revision++
                                        }
                                    }) { Text("Убрать фото") }
                                }
                                Row {
                                    TextButton(enabled = !busy, onClick = { pick(Document.OPEN) }) { Text("Импорт JSON") }
                                    TextButton(enabled = !busy, onClick = { pick(Document.SAVE) }) { Text("Экспорт JSON") }
                                }
                                Text("Темы сохраняют оформление без фото, звука, вибрации и автокоррекции.",
                                    style = MaterialTheme.typography.bodySmall)
                                for (slot in 1..3) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Тема $slot", Modifier.weight(1f))
                                        TextButton(onClick = {
                                            preferences.saveSlot(slot)
                                            message("Тема $slot сохранена")
                                        }) { Text("Сохранить") }
                                        TextButton(onClick = {
                                            if (preferences.restoreSlot(slot)) settings = preferences.settings()
                                            else message("Тема ещё не сохранена")
                                        }) { Text("Применить") }
                                    }
                                }
                                Option.entries.forEach { option ->
                                    val value = preferences.get(option)
                                    ListItem(headlineContent = { Text(option.title) },
                                        supportingContent = { Text(option.label(value)) },
                                        modifier = Modifier.clickable { editing = if (editing == option) null else option })
                                    if (editing == option) {
                                        fun select(index: Int) {
                                            preferences.select(option, index)
                                            settings = preferences.settings()
                                            editing = null
                                        }
                                        if (option.rgb) ColorOptions(value, ::select)
                                        else option.values.forEachIndexed { index, text ->
                                            TextButton(onClick = { select(index) }, modifier = Modifier.fillMaxWidth()) {
                                                Text(text)
                                            }
                                        }
                                    }
                                }
                                TextButton(onClick = {
                                    preferences.applyTheme(ThemeFormat.fields.associateWith { 0 })
                                    settings = preferences.settings()
                                    editing = null
                                }) { Text("Сбросить оформление") }
                            }
                        }
                        if (wide) Row {
                            Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { preview() }
                            Box(Modifier.weight(1f)) { controls() }
                        } else Column {
                            Box(Modifier.heightIn(max = this@BoxWithConstraints.maxHeight * 0.55f).verticalScroll(rememberScrollState())) { preview() }
                            Box(Modifier.weight(1f)) { controls() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorOptions(value: Int, select: (Int) -> Unit) {
    var rgb by remember(value) { mutableIntStateOf(if (value == 0) 0x6750a4 else value - 1) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).background(Color(rgb or 0xff000000.toInt())))
        Text("  #%06X".format(rgb), Modifier.weight(1f))
        TextButton(onClick = { select(0) }) { Text("Из темы") }
        TextButton(onClick = { select(rgb + 1) }) { Text("Применить") }
    }
    listOf("R", "G", "B").forEachIndexed { i, label ->
        val shift = (2 - i) * 8
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.width(22.dp))
            Slider((rgb shr shift and 255).toFloat(), {
                rgb = (rgb and (255 shl shift).inv()) or (it.roundToInt() shl shift)
            }, valueRange = 0f..255f)
        }
    }
}
