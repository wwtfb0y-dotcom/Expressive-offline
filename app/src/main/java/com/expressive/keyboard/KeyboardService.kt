package com.expressive.keyboard

import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodSubtype
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.*
import android.os.VibrationEffect
import android.os.Vibrator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ComposeKeyboardService : InputMethodService(), LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry get() = savedStateController.savedStateRegistry

    private var settings by mutableStateOf(KeyboardSettings())
    private var russian by mutableStateOf(false)
    private var shift by mutableStateOf(ShiftState.OFF)
    private var page by mutableIntStateOf(0)
    private var numeric by mutableStateOf(false)
    private var phone by mutableStateOf(false)
    private var emoji by mutableStateOf(false)
    private var editorAction by mutableIntStateOf(EditorInfo.IME_ACTION_NONE)
    private val typing = EditorTyping { dictionaries[russian] }
    private val loading = mutableSetOf<Boolean>()
    private var session by mutableIntStateOf(0)
    private val dictionaries = mutableMapOf<Boolean, LocalDictionary>()
    private var soundPool: SoundPool? = null
    private var soundStyle = 0
    private var sampleIds = emptyList<Int>()
    private var inputSurface: ComposeView? = null

    override fun onCreate() {
        super.onCreate()
        window.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onCreateInputView(): View {
        inputSurface?.disposeComposition()
        val service = this
        window.window?.decorView?.apply {
            setViewTreeLifecycleOwner(service)
            setViewTreeSavedStateRegistryOwner(service)
        }
        return ComposeView(this).apply {
            setViewTreeLifecycleOwner(service)
            setViewTreeSavedStateRegistryOwner(service)
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
            }
            setContent {
                key(session) {
                    ExpressiveTheme(settings) {
                        OfflineKeyboard(settings, russian, shift, page, numeric, phone, emoji, typing.candidates,
                            editorAction, typing.canCompose, ::press, ::pick, ::edit, ::openSettings, ::moveCursor)
                    }
                }
            }
            inputSurface = this
        }
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        session++
        settings = AppearancePreferences(this).settings()
        val type = attribute?.inputType ?: InputType.TYPE_NULL
        phone = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_PHONE
        numeric = phone || type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER
        typing.start(type, attribute?.imeOptions ?: 0, attribute?.privateImeOptions, settings.correct)
        if (typing.canCompose) loadDictionary(russian)
        editorAction = if (attribute != null && attribute.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION == 0)
            attribute.imeOptions and EditorInfo.IME_MASK_ACTION else EditorInfo.IME_ACTION_NONE
        shift = ShiftState.OFF
        page = 0
        emoji = false
        updateSound()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        finishWord()
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        session++
        typing.end()
        super.onFinishInput()
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
                                   candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (newSelStart != newSelEnd || candidatesEnd != newSelEnd) finishWord()
    }

    override fun onCurrentInputMethodSubtypeChanged(newSubtype: InputMethodSubtype?) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype)
        finishWord()
        russian = newSubtype?.languageTag?.startsWith("ru") == true
        if (typing.canCompose) loadDictionary(russian)
    }

    private fun loadDictionary(ru: Boolean) {
        if (ru in dictionaries || !loading.add(ru)) return
        lifecycleScope.launch {
            try {
                dictionaries[ru] = withContext(Dispatchers.IO) { readDictionary(ru) }
            } catch (_: java.io.IOException) {
                // Keep direct typing functional if a bundled file is unavailable.
            } finally {
                loading.remove(ru)
            }
        }
    }

    private fun readDictionary(russian: Boolean): LocalDictionary {
        val lang = if (russian) "ru" else "en"
        val typos = assets.open("dict/${lang}_typos.txt").bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                line.split(' ').takeIf { it.size == 2 }?.let { it[0] to it[1] }
            }.toMap()
        }
        return assets.open("dict/$lang.txt").bufferedReader().use { LocalDictionary(it.lineSequence(), typos) }
    }

    private fun finishWord() = typing.finishWord(currentInputConnection)

    private fun type(text: String) {
        currentInputConnection?.let { typing.type(it, text) }
    }

    private fun pick(value: String) = typing.pick(currentInputConnection, value)

    private fun moveCursor(code: Int) {
        if (code !in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT) return
        finishWord()
        sendDownUpKeyEvents(code)
    }

    private fun edit(action: Int) {
        finishWord()
        if (action == android.R.id.copy || action == android.R.id.paste || action == android.R.id.selectAll)
            currentInputConnection?.performContextMenuAction(action)
    }

    private fun openSettings() {
        finishWord()
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun press(key: KeyModel, value: String) {
        feedback(key.type)
        when (key.type) {
            KeyType.CHARACTER -> {
                type(value)
                if (shift == ShiftState.SINGLE) shift = ShiftState.OFF
            }
            KeyType.SHIFT -> shift = when (shift) {
                ShiftState.OFF -> ShiftState.SINGLE
                ShiftState.SINGLE -> ShiftState.CAPS_LOCK
                ShiftState.CAPS_LOCK -> ShiftState.OFF
            }
            KeyType.SPACE -> type(" ")
            KeyType.BACKSPACE -> {
                if (!typing.eraseLetter(currentInputConnection)) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
            KeyType.ENTER -> {
                finishWord()
                if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
            KeyType.MODE_SYMBOLS -> { finishWord(); page = if (page == 0) 1 else 0 }
            KeyType.SYMBOLS_PAGE -> page = if (page == 1) 2 else 1
            KeyType.GLOBE -> { finishWord(); russian = !russian; shift = ShiftState.OFF
                if (typing.canCompose) loadDictionary(russian)
            }
            KeyType.STICKERS -> { finishWord(); emoji = !emoji }
            KeyType.SPACER -> Unit
        }
    }

    private fun updateSound() {
        if (soundStyle == settings.sound) return
        soundStyle = settings.sound
        soundPool?.release()
        soundPool = null
        sampleIds = emptyList()
        val style = KeySoundStyle.synthesized.getOrNull(soundStyle - 2) ?: return
        val files = KeySounds.files(this, style) ?: return
        val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        soundPool = pool
        sampleIds = files.map { pool.load(it.absolutePath, 1) }
    }

    private fun feedback(type: KeyType) {
        when (settings.hapticMode) {
            0 -> inputSurface?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            2, 3, 4 -> {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Vibrator::class.java)
                val level = settings.hapticMode - 1
                val effect = VibrationEffect.createOneShot(4L * level, 80 * level)
                val audio = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()
                @Suppress("DEPRECATION")
                vibrator?.vibrate(effect, audio)
            }
        }
        if (soundStyle == 1) getSystemService(AudioManager::class.java).playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
        else sampleIds.getOrNull(if (type == KeyType.CHARACTER) 0 else 1)?.let {
            soundPool?.play(it, 1f, 1f, 0, 0, 1f)
        }
    }

    override fun onDestroy() {
        typing.end()
        soundPool?.release()
        inputSurface?.disposeComposition()
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}

/** One transient composition. No reference to the editor survives a method call. */
internal class EditorTyping(private val dictionary: () -> LocalDictionary?) {
    var candidates by mutableStateOf(emptyList<String>())
        private set
    var canCompose by mutableStateOf(false)
        private set
    private var word = ""

    fun start(type: Int, options: Int, privateOptions: String?, enabled: Boolean) {
        resetWord()
        canCompose = enabled && allowsCorrection(type, options, privateOptions)
    }

    fun end() {
        canCompose = false
        resetWord()
    }

    fun eraseLetter(ic: InputConnection?): Boolean {
        if (ic == null || !canCompose || word.isEmpty()) return false
        word = word.dropLast(1)
        if (word.isEmpty()) ic.commitText("", 1)
        else if (!ic.setComposingText(word, 1)) resetWord()
        candidates = dictionary()?.complete(word).orEmpty()
        return true
    }

    private fun resetWord() {
        word = ""
        candidates = emptyList()
    }

    fun finishWord(currentInputConnection: InputConnection?) {
        if (word.isNotEmpty()) currentInputConnection?.finishComposingText()
        resetWord()
    }

    fun type(ic: InputConnection, text: String) {
        if (!canCompose) {
            ic.commitText(text, 1)
            return
        }
        if (text.length == 1 && text[0].isLetter() && word.length < 40) {
            val composing = word + text
            if (ic.setComposingText(composing, 1)) {
                word = composing
                candidates = dictionary()?.complete(word).orEmpty()
            } else {
                finishWord(ic)
                ic.commitText(text, 1)
            }
        } else {
            ic.beginBatchEdit()
            try {
                if (word.isNotEmpty() && text == " ") ic.commitText(dictionary()?.correct(word) ?: word, 1)
                finishWord(ic)
                ic.commitText(text, 1)
            } finally {
                ic.endBatchEdit()
            }
        }
    }

    fun pick(currentInputConnection: InputConnection?, value: String) {
        if (!canCompose || word.isEmpty() || value !in candidates) return
        currentInputConnection?.commitText("$value ", 1)
        resetWord()
    }
}
