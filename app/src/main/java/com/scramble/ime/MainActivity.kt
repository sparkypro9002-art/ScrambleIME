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
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private var passwordVisible = false
    private var lastActionTimeMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // Ensure a persistent fixed layout exists in Direct Boot storage on first launch.
        ImePrefs.loadOrCreateLayout(this)
        setContentView(buildContentView())
    }

    private fun buildContentView(): View {
        val bgColor = getColor(R.color.kb_bg_tray)
        val primaryText = getColor(R.color.kb_text_primary)
        val secondaryText = getColor(R.color.kb_text_secondary)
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
                setTypeface(Typeface.SANS_SERIF, Typeface.BOLD)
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

        // Persistent fixed layout card
        val layoutCard = createCard()
        layoutCard.addView(
            createActionButton(R.string.btn_regenerate_layout) {
                ImePrefs.regenerateLayout(this@MainActivity)
                Toast.makeText(
                    this@MainActivity,
                    R.string.toast_layout_regenerated,
                    Toast.LENGTH_SHORT
                ).show()
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48))
        )
        layoutCard.addView(
            TextView(this).apply {
                text = getString(R.string.regenerate_desc)
                setTextColor(secondaryText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            },
            marginTop(8)
        )
        container.addView(layoutCard, marginTop(16))

        // Safe test box card
        val testCard = createCard()
        testCard.addView(
            TextView(this).apply {
                text = getString(R.string.test_section_title)
                setTextColor(primaryText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(Typeface.SANS_SERIF, Typeface.BOLD)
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
                setTypeface(Typeface.SANS_SERIF, Typeface.BOLD)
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
            setTextColor(getColor(R.color.kb_text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.SANS_SERIF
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
