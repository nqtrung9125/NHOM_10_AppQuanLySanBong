package com.nhom10.appquanlysanbong.ui.common

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import kotlin.math.roundToInt

internal fun WorkspaceContent.recordCard(
    context: Context,
    title: String,
    status: String,
    tone: Tone,
    body: WorkspaceContent.() -> Unit
) {
    val stackHeader = context.shouldStackRecordRow
    val header = LinearLayout(context).apply {
        orientation = if (stackHeader) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    val titleView = context.recordText(title, 16f, R.color.text_primary)
    val titleParams = if (stackHeader) {
        LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    } else {
        LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = context.recordDp(8) }
    }
    header.addView(titleView, titleParams)

    val pill = context.recordText(status, 12f, tone.textColor).apply {
        if (!stackHeader) maxWidth = context.recordDp(156)
        statusBadge(tone)
    }
    header.addView(pill, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
        if (stackHeader) topMargin = context.recordDp(6)
    })

    val card = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.bg_card)
        setPaddingRelative(context.recordDp(16), context.recordDp(16), context.recordDp(16), context.recordDp(6))
    }
    add(card)
    WorkspaceContent(card).apply {
        add(header, gap = 8)
        body()
    }
}

internal fun WorkspaceContent.recordInfo(@DrawableRes icon: Int, value: String) {
    val context = this.context
    add(TextView(context).apply {
        text = value
        textSize = 14f
        setTextColor(ContextCompat.getColor(context, R.color.text_muted))
        includeFontPadding = false
        leadingIcon(icon)
    }, gap = 8)
}

internal fun WorkspaceContent.recordAmount(context: Context, label: String, amount: String) {
    val stacked = context.shouldStackRecordRow
    val row = LinearLayout(context).apply {
        orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val labelParams = if (stacked) LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            else LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        addView(context.recordText(label, 14f, R.color.text_primary).apply {
            leadingIcon(R.drawable.ic_status_money)
        }, labelParams)
        addView(context.recordText(amount, 15f, R.color.brand), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            if (stacked) topMargin = context.recordDp(4) else marginStart = context.recordDp(12)
        })
    }
    add(row, gap = 8)
}

private fun Context.recordText(value: String, size: Float, color: Int) = TextView(this).apply {
    text = value
    textSize = size
    includeFontPadding = false
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(ContextCompat.getColor(context, color))
}

private fun Context.recordDp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

private val Context.shouldStackRecordRow: Boolean
    get() = resources.configuration.fontScale > 1.25f || resources.configuration.screenWidthDp < 350
