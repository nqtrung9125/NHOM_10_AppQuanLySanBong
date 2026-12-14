package com.nhom10.appquanlysanbong.ui.common

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.content.ContextCompat
import com.nhom10.appquanlysanbong.R

class WorkspaceContent(private val parent: LinearLayout) {
    internal val context: android.content.Context = parent.context

    enum class Tone(val textColor: Int, val surfaceColor: Int) {
        INFO(R.color.status_active_text, R.color.status_active_surface),
        WARNING(R.color.status_warning_text, R.color.status_warning_surface),
        SUCCESS(R.color.status_success_text, R.color.status_success_surface),
        DANGER(R.color.status_danger_text, R.color.status_danger_surface),
        NEUTRAL(R.color.status_muted_text, R.color.status_muted_surface)
    }

    fun heading(text: String, size: Float = 17f) {
        add(label(text, size, R.color.text_primary, bold = true).apply {
            if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        }, gap = 8)
    }

    fun paragraph(text: String) = text(text, 14f, R.color.text_muted)

    fun badge(text: String, tone: Tone = Tone.INFO) {
        val badge = label(text, 12f, tone.textColor).apply { statusBadge(tone) }
        parent.addView(badge, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })
    }

    fun emptyState(message: String) {
        add(label(message, 14f, R.color.text_muted).apply {
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        })
    }

    fun notice(message: String, tone: Tone = Tone.WARNING) {
        add(label(message, 14f, tone.textColor).apply {
            setBackgroundResource(R.drawable.bg_card)
            backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, tone.surfaceColor))
            setPaddingRelative(dp(14), dp(12), dp(14), dp(12))
        })
    }

    fun divider() {
        val line = View(context).apply {
            setBackgroundColor(ContextCompat.getColor(context, R.color.border_card))
        }
        parent.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, dp(1)).apply {
            topMargin = dp(4)
            bottomMargin = dp(8)
        })
    }

    fun valueRow(title: String, value: String, emphasized: Boolean = false, @DrawableRes icon: Int? = null) {
        val row = LinearLayout(context).apply {
            isBaselineAligned = true
            orientation = LinearLayout.HORIZONTAL
            addView(label(title, 14f, R.color.text_muted).apply {
                icon?.let { leadingIcon(it) }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            val valueColor = if (emphasized) R.color.brand else R.color.text_primary
            val valueSize = if (emphasized) 18f else 14f
            addView(label(value, valueSize, valueColor, bold = true).apply {
                gravity = Gravity.END
                setPaddingRelative(dp(8), 0, 0, 0)
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.35f))
        }
        add(row, gap = 8)
    }

    fun card(title: String, content: WorkspaceContent.() -> Unit) {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), dp(16), dp(16), dp(6))
            setBackgroundResource(R.drawable.bg_card)
            elevation = dp(1).toFloat()
        }
        add(container)
        WorkspaceContent(container).apply {
            heading(title, 16f)
            content()
        }
    }

    fun button(label: String, primary: Boolean = false, action: () -> Unit) {
        add(actionButton(label, if (primary) ButtonStyle.PRIMARY else ButtonStyle.OUTLINE, action))
    }

    internal fun dangerButton(label: String, action: () -> Unit) {
        add(actionButton(label, ButtonStyle.DANGER, action))
    }

    internal fun actionRow(
        primary: String, onPrimary: () -> Unit, secondary: String, danger: Boolean = false,
        onSecondary: () -> Unit
    ) {
        val stacked = context.resources.configuration.run { screenWidthDp < 360 || fontScale > 1.2f }
        val row = LinearLayout(context).apply {
            orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            isBaselineAligned = false
        }
        val secondaryStyle = if (danger) ButtonStyle.DANGER else ButtonStyle.OUTLINE
        row.addView(actionButton(primary, ButtonStyle.PRIMARY, onPrimary),
            if (stacked) LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            else LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(actionButton(secondary, secondaryStyle, onSecondary),
            if (stacked) LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) }
            else LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
        add(row)
    }

    private enum class ButtonStyle(val background: Int, val textColor: Int) {
        PRIMARY(R.drawable.bg_button_primary, R.color.surface),
        OUTLINE(R.drawable.bg_guest_outline, R.color.brand_chip),
        DANGER(R.drawable.bg_status_outline, R.color.status_danger_text)
    }

    private fun actionButton(label: String, style: ButtonStyle, action: () -> Unit) =
        AppCompatButton(context).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            minHeight = dp(48)
            setBackgroundResource(style.background)
            supportBackgroundTintList = null
            setPaddingRelative(dp(12), dp(10), dp(12), dp(10))
            setTextColor(ContextCompat.getColor(context, style.textColor))
            setOnClickListener { action() }
        }

    fun input(label: String, value: String = "", numeric: Boolean = false): AppCompatEditText {
        text(label, 14f, R.color.text_primary, bold = true)
        return AppCompatEditText(context).apply {
            hint = label
            setText(value)
            setSingleLine()
            textSize = 15f
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_muted))
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
            minHeight = dp(48)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundResource(R.drawable.bg_input)
            add(this)
        }
    }

    fun choice(label: String, options: List<String>, selected: Int = 0): Spinner {
        text(label, 14f, R.color.text_primary, bold = true)
        return Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_item, options).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            if (options.isNotEmpty()) setSelection(selected)
            minimumHeight = dp(48)
            contentDescription = label
            setBackgroundResource(R.drawable.bg_staff_select)
            setPaddingRelative(dp(12), 0, dp(36), 0)
            add(this)
        }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) {
        add(label(value, size, color, bold), gap = 8)
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(context).apply {
            text = value
            textSize = size
            includeFontPadding = false
            setTextColor(ContextCompat.getColor(context, color))
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    internal fun add(view: android.view.View, gap: Int = 12) {
        parent.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            bottomMargin = dp(gap)
        })
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
}
