package com.nhom10.appquanlysanbong.ui.common

import android.content.Context
import android.content.res.ColorStateList
import android.widget.Space
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import com.nhom10.appquanlysanbong.databinding.ItemQlMetricBinding
import com.nhom10.appquanlysanbong.databinding.ItemQlStatBinding
import android.view.View
import com.nhom10.appquanlysanbong.R

internal data class DashboardStat(
    val value: String,
    val label: String,
    val spokenValue: String? = null,
    @param:DrawableRes val icon: Int? = null,
    val tone: Tone = Tone.INFO,
    val onClick: (() -> Unit)? = null
)

internal fun WorkspaceContent.statistics(context: Context, vararg stats: DashboardStat): List<TextView> {
    val inflater = LayoutInflater.from(context)
    val columns = context.resources.configuration.run {
        when {
            screenWidthDp < 320 || fontScale > 1.55f -> 1
            stats.size != 3 || screenWidthDp < 360 || fontScale > 1.2f -> 2
            else -> 3
        }
    }
    val tiles = stats.map { stat ->
        ItemQlStatBinding.inflate(inflater).apply {
            val accent = ContextCompat.getColor(context, stat.tone.textColor)
            qlStatValue.text = stat.value
            qlStatValue.setTextColor(accent)
            qlStatValue.contentDescription = stat.spokenValue
            qlStatLabel.text = stat.label
            qlStatIcons.isVisible = stat.icon != null || stat.onClick != null
            qlStatIconBox.isVisible = stat.icon != null
            qlStatArrow.isVisible = stat.onClick != null
            stat.icon?.let {
                qlStatIcon.setImageResource(it)
                qlStatIcon.imageTintList = ColorStateList.valueOf(accent)
                qlStatIconBox.tintBackground(stat.tone.surfaceColor)
            }
            stat.onClick?.let { click ->
                root.isFocusable = true
                root.foreground = context.selectableForeground()
                root.clipToOutline = true
                root.setOnClickListener { click() }
            }
        }
    }
    tiles(context, columns, tiles.map { it.root })
    return tiles.map { it.qlStatValue }
}

internal fun WorkspaceContent.tiles(context: Context, columns: Int, views: List<View>) {
    val gap = context.resources.getDimensionPixelSize(R.dimen.space_s)
    views.chunked(columns).forEach { items ->
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            isBaselineAligned = false
        }
        repeat(columns) { index ->
            val tile = items.getOrNull(index) ?: Space(context)
            row.addView(tile, LinearLayout.LayoutParams(0, -1, 1f).apply {
                if (index > 0) marginStart = gap
            })
        }
        add(row)
    }
}

internal fun WorkspaceContent.occupancy(context: Context, court: String, percent: Int): ItemQlMetricBinding {
    val row = ItemQlMetricBinding.inflate(LayoutInflater.from(context))
    row.qlMetricLabel.text = court
    row.qlMetricValue.text = "$percent%"
    row.qlMetricProgress.progress = percent
    add(row.root)
    return row
}
