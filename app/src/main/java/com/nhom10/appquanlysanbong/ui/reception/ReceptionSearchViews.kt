package com.nhom10.appquanlysanbong.ui.reception

import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import kotlin.math.roundToInt

internal fun WorkspaceContent.receptionLookup(
    context: Context, query: String, hintText: String, onChange: (String) -> Unit, submit: (String) -> Unit
) {
    val stacked = context.resources.configuration.fontScale > 1.3f ||
        context.resources.configuration.screenWidthDp < 320
    val controls = LinearLayout(context).apply {
        orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    val search = AppCompatEditText(context).apply {
        hint = hintText
        inputType = InputType.TYPE_CLASS_TEXT
        imeOptions = EditorInfo.IME_ACTION_SEARCH
        filters = arrayOf(InputFilter.LengthFilter(100))
        setSingleLine()
        setText(query)
        textSize = 14f
        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        setHintTextColor(ContextCompat.getColor(context, R.color.text_muted))
        minHeight = context.lookupDp(48)
        setPaddingRelative(context.lookupDp(12), context.lookupDp(8), context.lookupDp(12), context.lookupDp(8))
        setBackgroundResource(R.drawable.bg_input)
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_lt_search, 0, 0, 0)
        compoundDrawablePadding = context.lookupDp(8)
        doAfterTextChanged { onChange(it?.toString().orEmpty()) }
        setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                submit(text.toString().trim())
                true
            } else false
        }
    }
    controls.addView(search, if (stacked) LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        else LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    val button = AppCompatButton(context).apply {
        text = "Tra cứu"
        isAllCaps = false
        minHeight = context.lookupDp(48)
        setPaddingRelative(context.lookupDp(16), context.lookupDp(8), context.lookupDp(16), context.lookupDp(8))
        setBackgroundResource(R.drawable.bg_button_primary)
        setTextColor(ContextCompat.getColor(context, android.R.color.white))
        setOnClickListener { submit(search.text.toString().trim()) }
    }
    controls.addView(button, LinearLayout.LayoutParams(if (stacked) MATCH_PARENT else WRAP_CONTENT, WRAP_CONTENT).apply {
        if (stacked) topMargin = context.lookupDp(8) else marginStart = context.lookupDp(8)
    })
    add(controls, gap = 8)
}

internal fun WorkspaceContent.receptionPageNavigation(page: Int, hasMore: Boolean, select: (Int) -> Unit) {
    if (page == 1 && !hasMore) return
    paragraph("Trang $page")
    if (page > 1) button("Trang trước") { select(page - 1) }
    if (hasMore) button("Trang sau") { select(page + 1) }
}

internal fun String.sqlDateLabel(): String = split('-').asReversed().joinToString("/")

internal fun String.sqlDateTimeLabel(): String =
    "${substringBefore('T').sqlDateLabel()} ${substringAfter('T', "").take(8)}".trimEnd()

private fun Context.lookupDp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
