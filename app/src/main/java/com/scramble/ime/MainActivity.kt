package com.scramble.ime

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private var passwordVisible = false
    private var lastActionTimeMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(buildContentView())
    }

    private fun buildContentView(): View {
        val bgColor = getColor(R.color.bg_oled)
        val primaryText = getColor(R.color.text_primary)
        val secondaryText = getColor(R.color.text_secondary)
        val basePad = dp(20)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(bgColor)
            isFillViewport = true
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val sys = insets.getInsets(
                        WindowInsets.Type.systemBars() or
                            WindowInsets.Type.displayCutout() or
                            WindowInsets.Type.ime()
                    )
                    view.setPadding(sys.left, sys.top, sys.right, sys.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    view.setPadding(
                        insets.systemWindowInsetLeft,
                        insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight,
                        insets.systemWindowInsetBottom
                    )
                }
                insets
            }
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(basePad, basePad, basePad, basePad)
        }
        scrollView.addView(
            container,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        // Header
        container.addView(
            TextView(this).apply {
                text = getString(R.string.app_name)
                setTextColor(primaryText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                setTypeface(typeface, Typeface.BOLD)
            }
        )
        container.addView(
            TextView(this).apply {
                text = getString(R.string.main_subtitle)
                setTextColor(secondaryText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            },
            marginTop(4)
        )

        // Setup buttons
        container.addView(
            createActionButton(R.string.btn_enable_ime) { openInputMethodSettings() },
            marginTop(20, height = dp(52))
        )
        container.addView(
            createActionButton(R.string.btn_select_ime) { showInputMethodPicker() },
            marginTop(12, height = dp(52))
        )

        // Shuffle toggle card (stored in device-protected storage)
        val toggleCard = createCard().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val toggleTextColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        toggleTextColumn.addView(
            TextView(this).apply {
                text = getString(R.string.toggle_shuffle_every_tap)
                setTextColor(primaryText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(typeface, Typeface.BOLD)
            }
        )
        toggleTextColumn.addView(
            TextView(this).apply {
                text = getString(R.string.toggle_shuffle_desc)
                setTextColor(secondaryText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            },
            marginTop(2)
        )
        toggleCard.addView(
            toggleTextColumn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(12)
            }
        )
        val shuffleSwitch = Switch(this).apply {
            isChecked = ImePrefs.isShuffleOnEveryTap(this@MainActivity)
            minHeight = dp(48)
            contentDescription = getString(R.string.toggle_shuffle_every_tap)
            setOnCheckedChangeListener { _, isChecked ->
                ImePrefs.setShuffleOnEveryTap(this@MainActivity, isChecked)
            }
        }
        toggleCard.addView(
            shuffleSwitch,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        container.addView(toggleCard, marginTop(16))

        // Safe test box card
        val testCard = createCard()
        testCard.addView(
            TextView(this).apply {
                text = getString(R.string.test_section_title)
                setTextColor(primaryText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(typeface, Typeface.BOLD)
            }
        )

        val testRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val enterStatus = TextView(this).apply {
            text = getString(R.string.test_enter_idle)
            setTextColor(secondaryText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }

        val passwordInput = EditText(this).apply {
            hint = getString(R.string.test_box_hint)
            setHintTextColor(secondaryText)
            setTextColor(primaryText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.MONOSPACE
            isSingleLine = true
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            background = getDrawable(R.drawable.button_surface_bg)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minHeight = dp(48)

            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE ||
                    actionId == EditorInfo.IME_ACTION_GO ||
                    actionId == EditorInfo.IME_ACTION_SEND
                ) {
                    lastActionTimeMs = System.currentTimeMillis()
                    enterStatus.text = getString(R.string.test_enter_action)
                    true
                } else {
                    false
                }
            }

            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_ENTER && event?.action == KeyEvent.ACTION_DOWN) {
                    val elapsed = System.currentTimeMillis() - lastActionTimeMs
                    if (elapsed > 250L) {
                        enterStatus.text = getString(R.string.test_enter_key)
                    }
                    true
                } else {
                    false
                }
            }
        }

        val toggleVisibilityButton = createActionButton(R.string.btn_show) { button ->
            passwordVisible = !passwordVisible
            val selection = passwordInput.selectionEnd.coerceAtLeast(0)
            val variation = if (passwordVisible) {
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            } else {
                InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            passwordInput.inputType = InputType.TYPE_CLASS_TEXT or variation
            passwordInput.typeface = Typeface.MONOSPACE
            passwordInput.setSelection(selection.coerceAtMost(passwordInput.text.length))
            button.text = getString(if (passwordVisible) R.string.btn_hide else R.string.btn_show)
        }

        testRow.addView(
            passwordInput,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        )
        testRow.addView(
            toggleVisibilityButton,
            LinearLayout.LayoutParams(dp(76), dp(48))
        )

        testCard.addView(testRow, marginTop(10))
        testCard.addView(enterStatus, marginTop(8))
        container.addView(testCard, marginTop(16))

        // Security checklist card
        val checklistCard = createCard()
        checklistCard.addView(
            TextView(this).apply {
                text = getString(R.string.checklist_title)
                setTextColor(primaryText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(typeface, Typeface.BOLD)
            }
        )
        checklistCard.addView(
            TextView(this).apply {
                text = getString(R.string.checklist_body)
                setTextColor(secondaryText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(dp(2).toFloat(), 1.15f)
            },
            marginTop(8)
        )
        container.addView(checklistCard, marginTop(16))

        return scrollView
    }

    private fun createCard(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = getDrawable(R.drawable.card_bg)
            val pad = dp(16)
            setPadding(pad, pad, pad, pad)
        }

    private fun createActionButton(textRes: Int, onClick: (Button) -> Unit): Button =
        Button(this).apply {
            text = getString(textRes)
            isAllCaps = false
            transformationMethod = null
            setTextColor(getColor(R.color.text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            background = getDrawable(R.drawable.button_surface_bg)
            backgroundTintList = null
            stateListAnimator = null
            elevation = 0f
            setOnClickListener { onClick(this) }
        }

    private fun marginTop(
        topDp: Int,
        height: Int = LinearLayout.LayoutParams.WRAP_CONTENT
    ): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height).apply {
            topMargin = dp(topDp)
        }

    private fun openInputMethodSettings() {
        try {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showInputMethodPicker() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
