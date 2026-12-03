package com.commanda.lite.ui

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.commanda.lite.R

/**
 * Renders and handles the terminal extra-keys bar with sticky CTRL and ALT modifiers.
 */
class ExtraKeysBarController(
    private val context: Context,
    private val container: LinearLayout,
    private val onSendInput: (String) -> Unit
) {

    private var ctrlActive = false
    private var altActive = false
    private var ctrlButton: TextView? = null
    private var altButton: TextView? = null

    fun setup() {
        container.removeAllViews()
        val keys = listOf(
            KeySpec("ESC") { onSendInput("\u001b") },
            KeySpec("TAB") { onSendInput("\t") },
            KeySpec("CTRL", isModifier = true) {
                ctrlActive = !ctrlActive
                updateModifierStyles()
            },
            KeySpec("ALT", isModifier = true) {
                altActive = !altActive
                updateModifierStyles()
            },
            KeySpec("/") { onSendInput("/") },
            KeySpec("-") { onSendInput("-") },
            KeySpec("|") { onSendInput("|") },
            KeySpec("~") { onSendInput("~") },
            KeySpec("LEFT") { onSendInput("\u001b[D") },
            KeySpec("DOWN") { onSendInput("\u001b[B") },
            KeySpec("UP") { onSendInput("\u001b[A") },
            KeySpec("RIGHT") { onSendInput("\u001b[C") },
            KeySpec("PASTE") { pasteClipboard() }
        )

        for (spec in keys) {
            val view = buildKeyButton(spec.label) { spec.onClick() }
            if (spec.label == "CTRL") ctrlButton = view
            if (spec.label == "ALT") altButton = view
            container.addView(view)
        }
        updateModifierStyles()
    }

    fun consumeCtrlModifier(): Boolean {
        val current = ctrlActive
        if (current) {
            ctrlActive = false
            updateModifierStyles()
        }
        return current
    }

    fun consumeAltModifier(): Boolean {
        val current = altActive
        if (current) {
            altActive = false
            updateModifierStyles()
        }
        return current
    }

    private fun pasteClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
        if (!text.isNullOrEmpty()) {
            onSendInput(text)
        }
    }

    private fun buildKeyButton(label: String, onClick: () -> Unit): TextView {
        val padH = dp(10)
        val marginH = dp(3)
        return TextView(context).apply {
            text = label
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setBackgroundColor(ContextCompat.getColor(context, R.color.key_bg))
            gravity = Gravity.CENTER
            setPadding(padH, dp(5), padH, dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(30)
            ).apply {
                setMargins(marginH, 0, marginH, 0)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun updateModifierStyles() {
        val activeBg = ContextCompat.getColor(context, R.color.key_bg_active)
        val normalBg = ContextCompat.getColor(context, R.color.key_bg)
        val activeText = ContextCompat.getColor(context, R.color.accent_active)
        val normalText = ContextCompat.getColor(context, R.color.text_primary)

        ctrlButton?.setBackgroundColor(if (ctrlActive) activeBg else normalBg)
        ctrlButton?.setTextColor(if (ctrlActive) activeText else normalText)
        altButton?.setBackgroundColor(if (altActive) activeBg else normalBg)
        altButton?.setTextColor(if (altActive) activeText else normalText)
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    private data class KeySpec(
        val label: String,
        val isModifier: Boolean = false,
        val onClick: () -> Unit
    )
}
