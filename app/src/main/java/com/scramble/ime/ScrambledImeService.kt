package com.scramble.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView

class ScrambledImeService : InputMethodService() {

    private enum class KeyboardPage {
        LETTERS,
        SYMBOLS_1,
        SYMBOLS_2
    }

    private val repeatHandler = Handler(Looper.getMainLooper())

    private var rootContainer: LinearLayout? = null
    private var currentLayout: FixedLayout? = null
    private var currentPage: KeyboardPage = KeyboardPage.LETTERS
    private var isShifted: Boolean = false
    private var isDeleting: Boolean = false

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
        currentLayout = ImePrefs.loadOrCreateLayout(this)

        val keyGapHalf = dpF(1.5f).toInt().coerceAtLeast(1)
        val basePadH = (dp(4) - keyGapHalf).coerceAtLeast(0)
        val basePadTop = dp(6)
        val basePadBottom = dp(8)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.kb_bg_tray))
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

        rootContainer = root
        renderKeyboard()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        applySecureWindowFlag()
        stopRepeatingDelete()
        // Always load the persistent saved layout; never auto-reshuffle on open or tap.
        currentLayout = ImePrefs.loadOrCreateLayout(this)
        if (!restarting) {
            currentPage = KeyboardPage.LETTERS
            isShifted = false
        }
        renderKeyboard()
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
            // Host window may not exist yet during early lifecycle callbacks.
        }
    }

    private fun renderKeyboard() {
        val root = rootContainer ?: return
        val layout = currentLayout ?: ImePrefs.loadOrCreateLayout(this).also { currentLayout = it }

        root.removeAllViews()

        val keyGapHalf = dpF(1.5f).toInt().coerceAtLeast(1)
        val rowGapV = dp(5)
        val numberHeight = dp(38)
        val keyHeight = dp(46)
        val keyCorner = dpF(6f)
        val pillCorner = dpF(23f)

        val surfaceColor = getColor(R.color.kb_key_surface)
        val modifierColor = getColor(R.color.kb_key_modifier)
        val enterColor = getColor(R.color.kb_enter_blue)

        // Row 1: Fixed scrambled number row (0-9, 38dp).
        val numberRow = createRow(weightSum = 10f, topMargin = 0)
        for (digit in layout.digits) {
            val key = createTextKey(
                label = digit.toString(),
                textSizeSp = 15f,
                bgColor = surfaceColor,
                cornerRadiusPx = keyCorner
            ) {
                commitText(digit.toString())
            }
            addWeighted(numberRow, key, weight = 1f, height = numberHeight, marginH = keyGapHalf)
        }
        root.addView(numberRow)

        // Rows 2-4: Exact 5-row staggered geometry (10 / 9 / 7 + modifiers).
        when (currentPage) {
            KeyboardPage.LETTERS -> {
                val letters = if (isShifted) layout.letters.uppercase() else layout.letters
                root.addView(buildMainRow2(letters.substring(0, 10), keyHeight, keyGapHalf, rowGapV, surfaceColor, keyCorner))
                root.addView(buildMainRow3(letters.substring(10, 19), keyHeight, keyGapHalf, rowGapV, surfaceColor, keyCorner))
                root.addView(buildLettersRow4(letters.substring(19, 26), keyHeight, keyGapHalf, rowGapV, surfaceColor, modifierColor, keyCorner))
            }
            KeyboardPage.SYMBOLS_1 -> {
                val syms = layout.symbols
                root.addView(buildMainRow2(syms.substring(0, 10), keyHeight, keyGapHalf, rowGapV, surfaceColor, keyCorner))
                root.addView(buildMainRow3(syms.substring(10, 19), keyHeight, keyGapHalf, rowGapV, surfaceColor, keyCorner))
                root.addView(
                    buildSymbolsRow4(
                        leftLabel = getString(R.string.key_sym_page2),
                        onLeftClick = {
                            currentPage = KeyboardPage.SYMBOLS_2
                            renderKeyboard()
                        },
                        chars = syms.substring(19, 26),
                        keyHeight = keyHeight,
                        keyGapHalf = keyGapHalf,
                        rowGapV = rowGapV,
                        surfaceColor = surfaceColor,
                        modifierColor = modifierColor,
                        keyCorner = keyCorner
                    )
                )
            }
            KeyboardPage.SYMBOLS_2 -> {
                val remaining = layout.symbols.substring(26)
                root.addView(buildSymbolsPage2Row2(remaining, keyHeight, keyGapHalf, rowGapV, surfaceColor, keyCorner))
                // Keep empty row 3 with exact 46dp height so switching pages never jumps vertically.
                root.addView(createSpacerRow(keyHeight, rowGapV))
                root.addView(
                    buildSymbolsRow4(
                        leftLabel = getString(R.string.key_sym_page1),
                        onLeftClick = {
                            currentPage = KeyboardPage.SYMBOLS_1
                            renderKeyboard()
                        },
                        chars = null,
                        keyHeight = keyHeight,
                        keyGapHalf = keyGapHalf,
                        rowGapV = rowGapV,
                        surfaceColor = surfaceColor,
                        modifierColor = modifierColor,
                        keyCorner = keyCorner
                    )
                )
            }
        }

        // Row 5: Bottom action row (?123/ABC 1.5x, globe 1x, space 4.5x, '.' 1x, Enter pill 1.8x).
        val actionRow = createRow(weightSum = 9.8f, topMargin = rowGapV)

        val modeLabel = getString(
            if (currentPage == KeyboardPage.LETTERS) R.string.key_sym_page1 else R.string.key_abc
        )
        val modeKey = createTextKey(
            label = modeLabel,
            textSizeSp = 14f,
            bgColor = modifierColor,
            cornerRadiusPx = keyCorner
        ) {
            currentPage = if (currentPage == KeyboardPage.LETTERS) {
                KeyboardPage.SYMBOLS_1
            } else {
                KeyboardPage.LETTERS
            }
            renderKeyboard()
        }
        addWeighted(actionRow, modeKey, weight = 1.5f, height = keyHeight, marginH = keyGapHalf)

        val globeKey = createIconKey(
            iconRes = R.drawable.ic_key_globe,
            descriptionRes = R.string.desc_switch_kb,
            bgColor = modifierColor,
            cornerRadiusPx = keyCorner
        ) {
            switchKeyboard()
        }
        addWeighted(actionRow, globeKey, weight = 1.0f, height = keyHeight, marginH = keyGapHalf)

        val spaceKey = createTextKey(
            label = "",
            textSizeSp = 14f,
            bgColor = surfaceColor,
            cornerRadiusPx = keyCorner
        ) {
            commitText(" ")
        }.apply {
            contentDescription = getString(R.string.desc_space)
        }
        addWeighted(actionRow, spaceKey, weight = 4.5f, height = keyHeight, marginH = keyGapHalf)

        val periodKey = createTextKey(
            label = getString(R.string.key_period),
            textSizeSp = 20f,
            bgColor = surfaceColor,
            cornerRadiusPx = keyCorner
        ) {
            commitText(".")
        }
        addWeighted(actionRow, periodKey, weight = 1.0f, height = keyHeight, marginH = keyGapHalf)

        val enterKey = createIconKey(
            iconRes = R.drawable.ic_key_enter,
            descriptionRes = R.string.desc_enter,
            bgColor = enterColor,
            cornerRadiusPx = pillCorner
        ) {
            handleEnter()
        }
        addWeighted(actionRow, enterKey, weight = 1.8f, height = keyHeight, marginH = keyGapHalf)

        root.addView(actionRow)
    }

    private fun buildMainRow2(
        chars: String,
        keyHeight: Int,
        keyGapHalf: Int,
        rowGapV: Int,
        surfaceColor: Int,
        keyCorner: Float
    ): LinearLayout {
        val row = createRow(weightSum = 10f, topMargin = rowGapV)
        for (ch in chars) {
            val key = createTextKey(
                label = ch.toString(),
                textSizeSp = 20f,
                bgColor = surfaceColor,
                cornerRadiusPx = keyCorner
            ) {
                commitText(ch.toString())
            }
            addWeighted(row, key, weight = 1f, height = keyHeight, marginH = keyGapHalf)
        }
        return row
    }

    private fun buildMainRow3(
        chars: String,
        keyHeight: Int,
        keyGapHalf: Int,
        rowGapV: Int,
        surfaceColor: Int,
        keyCorner: Float
    ): LinearLayout {
        val row = createRow(weightSum = 10f, topMargin = rowGapV)
        // 0.5 key-width empty side margins for authentic staggered alignment.
        row.addView(
            Space(this),
            LinearLayout.LayoutParams(0, keyHeight, 0.5f).apply {
                marginStart = keyGapHalf
            }
        )
        for (ch in chars) {
            val key = createTextKey(
                label = ch.toString(),
                textSizeSp = 20f,
                bgColor = surfaceColor,
                cornerRadiusPx = keyCorner
            ) {
                commitText(ch.toString())
            }
            addWeighted(row, key, weight = 1f, height = keyHeight, marginH = keyGapHalf)
        }
        row.addView(
            Space(this),
            LinearLayout.LayoutParams(0, keyHeight, 0.5f).apply {
                marginEnd = keyGapHalf
            }
        )
        return row
    }

    private fun buildLettersRow4(
        chars: String,
        keyHeight: Int,
        keyGapHalf: Int,
        rowGapV: Int,
        surfaceColor: Int,
        modifierColor: Int,
        keyCorner: Float
    ): LinearLayout {
        val row = createRow(weightSum = 10f, topMargin = rowGapV)
        val shiftKey = createIconKey(
            iconRes = if (isShifted) R.drawable.ic_key_shift_active else R.drawable.ic_key_shift,
            descriptionRes = R.string.desc_shift,
            bgColor = modifierColor,
            cornerRadiusPx = keyCorner
        ) {
            isShifted = !isShifted
            renderKeyboard()
        }
        addWeighted(row, shiftKey, weight = 1.5f, height = keyHeight, marginH = keyGapHalf)

        for (ch in chars) {
            val key = createTextKey(
                label = ch.toString(),
                textSizeSp = 20f,
                bgColor = surfaceColor,
                cornerRadiusPx = keyCorner
            ) {
                commitText(ch.toString())
            }
            addWeighted(row, key, weight = 1f, height = keyHeight, marginH = keyGapHalf)
        }

        val backspaceKey = createBackspaceKey(modifierColor, keyCorner)
        addWeighted(row, backspaceKey, weight = 1.5f, height = keyHeight, marginH = keyGapHalf)
        return row
    }

    private fun buildSymbolsRow4(
        leftLabel: String,
        onLeftClick: () -> Unit,
        chars: String?,
        keyHeight: Int,
        keyGapHalf: Int,
        rowGapV: Int,
        surfaceColor: Int,
        modifierColor: Int,
        keyCorner: Float
    ): LinearLayout {
        val row = createRow(weightSum = 10f, topMargin = rowGapV)
        val leftKey = createTextKey(
            label = leftLabel,
            textSizeSp = 14f,
            bgColor = modifierColor,
            cornerRadiusPx = keyCorner,
            onClick = onLeftClick
        )
        addWeighted(row, leftKey, weight = 1.5f, height = keyHeight, marginH = keyGapHalf)

        if (chars != null) {
            for (ch in chars) {
                val key = createTextKey(
                    label = ch.toString(),
                    textSizeSp = 20f,
                    bgColor = surfaceColor,
                    cornerRadiusPx = keyCorner
                ) {
                    commitText(ch.toString())
                }
                addWeighted(row, key, weight = 1f, height = keyHeight, marginH = keyGapHalf)
            }
        } else {
            row.addView(Space(this), LinearLayout.LayoutParams(0, keyHeight, 7f))
        }

        val backspaceKey = createBackspaceKey(modifierColor, keyCorner)
        addWeighted(row, backspaceKey, weight = 1.5f, height = keyHeight, marginH = keyGapHalf)
        return row
    }

    private fun buildSymbolsPage2Row2(
        chars: String,
        keyHeight: Int,
        keyGapHalf: Int,
        rowGapV: Int,
        surfaceColor: Int,
        keyCorner: Float
    ): LinearLayout {
        val row = createRow(weightSum = 10f, topMargin = rowGapV)
        val totalSpacerWeight = (10 - chars.length).coerceAtLeast(0).toFloat()
        val sideSpacerWeight = totalSpacerWeight / 2f
        if (sideSpacerWeight > 0f) {
            row.addView(
                Space(this),
                LinearLayout.LayoutParams(0, keyHeight, sideSpacerWeight).apply {
                    marginStart = keyGapHalf
                }
            )
        }
        for (ch in chars) {
            val key = createTextKey(
                label = ch.toString(),
                textSizeSp = 20f,
                bgColor = surfaceColor,
                cornerRadiusPx = keyCorner
            ) {
                commitText(ch.toString())
            }
            addWeighted(row, key, weight = 1f, height = keyHeight, marginH = keyGapHalf)
        }
        if (sideSpacerWeight > 0f) {
            row.addView(
                Space(this),
                LinearLayout.LayoutParams(0, keyHeight, sideSpacerWeight).apply {
                    marginEnd = keyGapHalf
                }
            )
        }
        return row
    }

    private fun createRow(weightSum: Float, topMargin: Int): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            this.weightSum = weightSum
            disableAllFeedback(this)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                this.topMargin = topMargin
            }
        }

    private fun createSpacerRow(height: Int, topMargin: Int): Space =
        Space(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                height
            ).apply {
                this.topMargin = topMargin
            }
        }

    private fun addWeighted(
        row: LinearLayout,
        view: View,
        weight: Float,
        height: Int,
        marginH: Int
    ) {
        val lp = LinearLayout.LayoutParams(0, height, weight).apply {
            marginStart = marginH
            marginEnd = marginH
        }
        row.addView(view, lp)
    }

    private fun createRoundedKeyBackground(color: Int, cornerRadiusPx: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = cornerRadiusPx
        }

    private fun createTextKey(
        label: String,
        textSizeSp: Float,
        bgColor: Int,
        cornerRadiusPx: Float,
        onClick: () -> Unit
    ): TextView =
        TextView(this).apply {
            text = label
            setTextColor(getColor(R.color.kb_text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
            typeface = Typeface.SANS_SERIF
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
            background = createRoundedKeyBackground(bgColor, cornerRadiusPx)
            backgroundTintList = null
            foreground = null
            stateListAnimator = null
            outlineProvider = null
            elevation = 0f
            translationZ = 0f
            isClickable = true
            isFocusable = false
            isFocusableInTouchMode = false
            disableAllFeedback(this)
            setOnClickListener { onClick() }
        }

    private fun createIconKey(
        iconRes: Int,
        descriptionRes: Int,
        bgColor: Int,
        cornerRadiusPx: Float,
        onClick: () -> Unit
    ): ImageButton =
        ImageButton(this).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(descriptionRes)
            setPadding(0, 0, 0, 0)
            background = createRoundedKeyBackground(bgColor, cornerRadiusPx)
            backgroundTintList = null
            foreground = null
            stateListAnimator = null
            outlineProvider = null
            elevation = 0f
            translationZ = 0f
            isFocusable = false
            isFocusableInTouchMode = false
            disableAllFeedback(this)
            setOnClickListener { onClick() }
        }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBackspaceKey(bgColor: Int, cornerRadiusPx: Float): ImageButton =
        ImageButton(this).apply {
            setImageResource(R.drawable.ic_key_backspace)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(R.string.desc_backspace)
            setPadding(0, 0, 0, 0)
            background = createRoundedKeyBackground(bgColor, cornerRadiusPx)
            backgroundTintList = null
            foreground = null
            stateListAnimator = null
            outlineProvider = null
            elevation = 0f
            translationZ = 0f
            isFocusable = false
            isFocusableInTouchMode = false
            disableAllFeedback(this)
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
                // Deletion fires on ACTION_DOWN / repeat timer to support continuous delete.
            }
        }

    private fun disableAllFeedback(view: View) {
        view.isSoundEffectsEnabled = false
        view.isHapticFeedbackEnabled = false
        view.defaultFocusHighlightEnabled = false
    }

    private fun commitText(text: String) {
        currentInputConnection?.commitText(text, 1)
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

    private fun dp(value: Int): Int = dpF(value.toFloat()).toInt()

    private fun dpF(value: Float): Float =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics
        )

    companion object {
        private const val DELETE_INITIAL_DELAY_MS = 400L
        private const val DELETE_REPEAT_INTERVAL_MS = 65L
    }
}
