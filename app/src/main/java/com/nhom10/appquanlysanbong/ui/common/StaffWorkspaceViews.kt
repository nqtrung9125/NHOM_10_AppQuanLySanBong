package com.nhom10.appquanlysanbong.ui.common

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.databinding.ItemQlMenuBinding
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone

internal data class StaffAction(
    val title: String,
    val icon: Int,
    val description: String? = null,
    val tone: Tone = Tone.INFO,
    val select: () -> Unit
)

internal fun WorkspaceContent.actions(context: Context, title: String, vararg items: StaffAction) {
    if (title.isNotBlank()) heading(title)
    items.forEach { action -> add(actionTile(context, action).root, gap = 8) }
}

internal fun WorkspaceContent.actionGrid(context: Context, title: String, vararg items: StaffAction) {
    if (title.isNotBlank()) heading(title)
    val columns = context.resources.configuration.run {
        when {
            screenWidthDp < 320 || fontScale > 1.55f -> 1
            screenWidthDp >= 600 && fontScale < 1.2f -> 3
            else -> 2
        }
    }
    val cards = items.map { action ->
        actionTile(context, action).apply {
            if (columns > 1) {
                root.orientation = LinearLayout.VERTICAL
                root.gravity = Gravity.START
                qlMenuText.layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                    topMargin = context.resources.getDimensionPixelSize(R.dimen.space_s)
                }
                qlMenuChevron.isVisible = false
            }
        }.root
    }
    tiles(context, columns, cards)
}

private fun actionTile(context: Context, action: StaffAction) =
    ItemQlMenuBinding.inflate(LayoutInflater.from(context)).apply {
        qlMenuIcon.setImageResource(action.icon)
        qlMenuIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, action.tone.textColor))
        qlMenuIconBox.tintBackground(action.tone.surfaceColor)
        qlMenuLabel.text = action.title
        qlMenuDescription.text = action.description
        qlMenuDescription.isVisible = !action.description.isNullOrBlank()
        root.clipToOutline = true
        root.setOnClickListener { action.select() }
    }

internal fun Context.selectableForeground(): Drawable? {
    val attr = TypedValue()
    return if (theme.resolveAttribute(android.R.attr.selectableItemBackground, attr, true)) {
        ContextCompat.getDrawable(this, attr.resourceId)
    } else null
}

internal fun WorkspaceContent.filters(
    context: Context, labels: List<String>, current: Int, select: (Int) -> Unit
) {
    val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    val target = context.resources.getDimensionPixelSize(R.dimen.choice_touch_target)
    val gap = context.resources.getDimensionPixelSize(R.dimen.space_s)
    val scroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        addView(row)
    }
    labels.forEachIndexed { index, label ->
        val active = current == index
        val chip = AppCompatButton(context).apply {
            text = label
            isAllCaps = false
            minHeight = target
            minWidth = target
            setBackgroundResource(R.drawable.bg_choice_control)
            supportBackgroundTintList = null
            setPaddingRelative(gap + gap / 2, gap / 2, gap + gap / 2, gap / 2)
            setTextColor(ContextCompat.getColorStateList(context, R.color.choice_text))
            setChipSelected(active)
            setOnClickListener { select(index) }
        }
        row.addView(chip, LinearLayout.LayoutParams(-2, -2).apply {
            if (index > 0) marginStart = gap
        })
        if (active) scroll.post {
                chip.requestRectangleOnScreen(android.graphics.Rect(0, 0, chip.width, chip.height), true)
        }
    }
    add(scroll)
}

