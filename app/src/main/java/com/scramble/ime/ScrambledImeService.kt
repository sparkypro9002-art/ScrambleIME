package com.scramble.ime

import android.annotation.SuppressLint
import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Space

class ScrambledImeService : InputMethodService() {

    private val shuffler = KeyShuffler()
    private val repeatHandler = Handler(Looper.getMainLooper())

    private var rootContainer: LinearLayout? = null
    private var gridContainer: LinearLayout? = null
    private var shiftButton: Button? = null
    private var symButton: Button? = null

    private var keyButtons: List<Button> = emptyList()
    private var currentChars: List<Char> = emptyList()
    private var renderedSymbolsMode: Boolean? = null

    private var isShifted = false
    private var isSymbolsMode = false
    private var isDeleting = false

    private val deleteRepeatRunnable = object : Runnable {
        override fun run() {
            if (!isDeleting) return
            deleteOneChar()
            repeatHandler.postDelayed(this, DELETE_REPEAT_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        applySecureWindowFlag()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        applySecureWindowFlag()

        val bgColor = getColor(R.color.bg_oled)
        val basePadH = dp(4)
        val basePadTop = dp(6)
        val basePadBottom = dp(8)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            setPadding(basePadH, basePadTop, basePadH, basePadBottom)
            disableAllFeedback(this)
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val sys = insets.getInsets(
                        WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout()
                    )
                    view.setPadding(
                        basePadH + sys.left,
                        basePadTop,
                        basePadH + sys.right,
                        basePadBottom + sys.bottom
                    )
                } else {
                    @Suppress("DEPRECATION")
                    view.setPadding(
                        basePadH + insets.systemWindowInsetLeft,
                        basePadTop,
                        basePadH + insets.systemWindowInsetRight,
                        basePadBottom + insets.systemWindowInsetBottom
                    )
                }
                insets
            }
        }

        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            disableAllFeedback(this)
        }
        root.addView(
            grid,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        root.addView(buildControlRow())

        rootContainer = root
        gridContainer = grid
        renderedSymbolsMode = null
        renderShuffledKeys()

        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        applySecureWindowFlag()
        stopRepeatingDelete()
        if (!restarting) {
            isShifted = false
            isSymbolsMode = false
        }
        updateControlLabels()
        renderShuffledKeys()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        applySecureWindowFlag()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        stopRepeatingDelete()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        stopRepeatingDelete()
        super.onDestroy()
    }

    private fun applySecureWindowFlag() {
        try {
            window?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } catch (_: Throwable) {
            // Some host windows may not be initialized yet during early lifecycle callbacks.
        }
    }

    private fun buildGridIfNeeded() {
        val grid = gridContainer ?: return
        if (renderedSymbolsMode == isSymbolsMode && keyButtons.isNotEmpty()) {
            return
        }

        grid.removeAllViews()
        val rowSizes = if (isSymbolsMode) SYMBOL_ROW_SIZES else MAIN_ROW_SIZES
        val keyMargin = dp(2)
        val keyHeight = dp(48)
        val createdButtons = ArrayList<Button>(rowSizes.sum())

        for (rowIndex in rowSizes.indices) {
            val cols = rowSizes[rowIndex]
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                disableAllFeedback(this)
            }

            // Center the 9-key bottom row in symbols mode so every key keeps identical width.
            val needsCenterSpacer = isSymbolsMode && cols == 9
            if (needsCenterSpacer) {
                row.weightSum = 10f
                row.addView(Space(this), LinearLayout.LayoutParams(0, keyHeight, 0.5f))
            } else {
                row.weightSum = cols.toFloat()
            }

            for (col in 0 until cols) {
                val slotIndex = createdButtons.size
                val button = createFlatKeyButton(isControl = false).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                    setOnClickListener { onCharacterKeyPressed(slotIndex) }
                }
                val lp = LinearLayout.LayoutParams(0, keyHeight, 1f).apply {
                    setMargins(keyMargin, keyMargin, keyMargin, keyMargin)
                }
                row.addView(button, lp)
                createdButtons.add(button)
            }

            if (needsCenterSpacer) {
                row.addView(Space(this), LinearLayout.LayoutParams(0, keyHeight, 0.5f))
            }

            grid.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        keyButtons = createdButtons
        renderedSymbolsMode = isSymbolsMode
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildControlRow(): LinearLayout {
        val margin = dp(2)
        val height = dp(46)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 5f
            setPadding(0, dp(4), 0, 0)
            disableAllFeedback(this)
        }

        val shift = createFlatKeyButton(isControl = true).apply {
            text = getString(R.string.key_shift_off)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnClickListener {
                isShifted = !isShifted
                updateControlLabels()
                renderShuffledKeys()
            }
        }
        shiftButton = shift

        val sym = createFlatKeyButton(isControl = true).apply {
            text = getString(R.string.key_sym)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnClickListener {
                isSymbolsMode = !isSymbolsMode
                updateControlLabels()
                renderShuffledKeys()
            }
        }
        symButton = sym

        val kb = createFlatKeyButton(isControl = true).apply {
            text = getString(R.string.key_kb)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnClickListener { switchKeyboard() }
        }

        val del = createFlatKeyButton(isControl = true).apply {
            text = getString(R.string.key_del)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        stopRepeatingDelete()
                        isDeleting = true
                        deleteOneChar()
                        repeatHandler.postDelayed(deleteRepeatRunnable, DELETE_INITIAL_DELAY_MS)
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        stopRepeatingDelete()
                        view.performClick()
                        true
                    }
                    MotionEvent.ACTION_CANCEL,
                    MotionEvent.ACTION_OUTSIDE -> {
                        stopRepeatingDelete()
                        true
                    }
                    else -> true
                }
            }
            setOnClickListener {
                // Deletion is dispatched on ACTION_DOWN / repeat timer to support continuous delete.
            }
        }

        val enter = createFlatKeyButton(isControl = true).apply {
            text = getString(R.string.key_enter)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setOnClickListener { handleEnter() }
        }

        val controls = listOf(shift, sym, kb, del, enter)
        for (button in controls) {
            val lp = LinearLayout.LayoutParams(0, height, 1f).apply {
                setMargins(margin, margin, margin, margin)
            }
            row.addView(button, lp)
        }

        return row
    }

    private fun createFlatKeyButton(isControl: Boolean): Button {
        val bgRes = if (isControl) R.drawable.control_flat_bg else R.drawable.key_flat_bg
        val textColor = getColor(R.color.text_primary)
        return Button(this).apply {
            background = getDrawable(bgRes)?.mutate()
            backgroundTintList = null
            foreground = null
            stateListAnimator = null
            outlineProvider = null
            elevation = 0f
            translationZ = 0f
            minWidth = 0
            minHeight = 0
            minimumWidth = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
            includeFontPadding = false
            gravity = Gravity.CENTER
            isAllCaps = false
            transformationMethod = null
            maxLines = 1
            isFocusable = false
            isFocusableInTouchMode = false
            setTextColor(textColor)
            disableAllFeedback(this)
        }
    }

    private fun disableAllFeedback(view: View) {
        view.isSoundEffectsEnabled = false
        view.isHapticFeedbackEnabled = false
        view.defaultFocusHighlightEnabled = false
    }

    private fun updateControlLabels() {
        shiftButton?.text = getString(
            if (isShifted) R.string.key_shift_on else R.string.key_shift_off
        )
        symButton?.text = getString(
            if (isSymbolsMode) R.string.key_abc else R.string.key_sym
        )
    }

    private fun renderShuffledKeys() {
        buildGridIfNeeded()
        val nextChars = if (isSymbolsMode) {
            shuffler.shuffleSymbols()
        } else {
            shuffler.shuffleAlphanumeric(uppercase = isShifted)
        }

        currentChars = nextChars
        val spaceLabel = getString(R.string.key_space_label)
        val count = minOf(keyButtons.size, nextChars.size)
        for (i in 0 until count) {
            val ch = nextChars[i]
            keyButtons[i].text = if (ch == ' ') spaceLabel else ch.toString()
        }
    }

    private fun onCharacterKeyPressed(slotIndex: Int) {
        val ch = currentChars.getOrNull(slotIndex) ?: return
        currentInputConnection?.commitText(ch.toString(), 1)
        if (ImePrefs.isShuffleOnEveryTap(this)) {
            renderShuffledKeys()
        }
    }

    private fun deleteOneChar() {
        currentInputConnection?.deleteSurroundingText(1, 0)
    }

    private fun stopRepeatingDelete() {
        isDeleting = false
        repeatHandler.removeCallbacks(deleteRepeatRunnable)
    }

    private fun switchKeyboard() {
        val switched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                switchToNextInputMethod(false)
            } catch (_: Throwable) {
                false
            }
        } else {
            false
        }
        if (!switched) {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        if (info != null) {
            val noEnterAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
            val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
            val shouldPerformAction = !noEnterAction && (
                action == EditorInfo.IME_ACTION_DONE ||
                    action == EditorInfo.IME_ACTION_GO ||
                    action == EditorInfo.IME_ACTION_SEND
                )
            if (shouldPerformAction) {
                ic.performEditorAction(action)
            }
        }
        sendKeyDownUp(ic, KeyEvent.KEYCODE_ENTER)
    }

    private fun sendKeyDownUp(ic: InputConnection, keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        val flags = KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE
        ic.sendKeyEvent(
            KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, flags)
        )
        ic.sendKeyEvent(
            KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, flags)
        )
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        private val MAIN_ROW_SIZES = intArrayOf(9, 9, 9, 9)
        private val SYMBOL_ROW_SIZES = intArrayOf(10, 10, 10, 9)
        private const val DELETE_INITIAL_DELAY_MS = 400L
        private const val DELETE_REPEAT_INTERVAL_MS = 65L
    }
}
