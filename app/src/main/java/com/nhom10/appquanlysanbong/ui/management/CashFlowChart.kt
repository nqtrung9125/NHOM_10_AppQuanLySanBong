package com.nhom10.appquanlysanbong.ui.management

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.CashFlowPoint
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private val vietnamese = Locale.forLanguageTag("vi-VN")

internal fun BigDecimal.reportVnd(): String = "${NumberFormat.getIntegerInstance(vietnamese).format(this)} đ"

internal fun WorkspaceContent.cashFlowChart(context: Context, points: List<CashFlowPoint>) {
    if (points.isEmpty()) {
        paragraph("Chưa có số liệu theo thời gian.")
        return
    }

    val legend = LinearLayout(context).apply {
        orientation = if (resources.configuration.fontScale > 1.3f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        addView(chartKey(context, "Tổng thu", R.color.chart_gross))
        addView(chartKey(context, "Thu ròng", R.color.chart_net))
    }
    add(legend, gap = 4)
    paragraph("Số tiền tính bằng đồng")
    val chart = CashFlowChart(context, points)
    val scroll = HorizontalScrollView(context).apply {
        isFillViewport = true
        addView(chart, FrameLayout.LayoutParams(chart.preferredWidth, chart.preferredHeight))
    }
    add(scroll)
}

private fun chartKey(context: Context, label: String, color: Int): View = LinearLayout(context).apply {
    gravity = Gravity.CENTER_VERTICAL
    minimumHeight = context.chartDp(28)
    setPaddingRelative(0, 0, context.chartDp(20), 0)
    addView(View(context).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        background = GradientDrawable().apply {
            cornerRadius = context.chartDp(3).toFloat()
            setColor(ContextCompat.getColor(context, color))
        }
    }, LinearLayout.LayoutParams(context.chartDp(12), context.chartDp(12)).apply {
        marginEnd = context.chartDp(6)
    })
    addView(TextView(context).apply {
        text = label
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
    })
}

private class CashFlowChart(context: Context, private val points: List<CashFlowPoint>) : View(context) {
    private val labelSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = labelSize }
    private val grossColor = ContextCompat.getColor(context, R.color.chart_gross)
    private val netColor = ContextCompat.getColor(context, R.color.chart_net)
    private val gridColor = ContextCompat.getColor(context, R.color.chart_grid)
    private val axisColor = ContextCompat.getColor(context, R.color.border_input)
    private val labelColor = ContextCompat.getColor(context, R.color.text_muted)
    private val valueColor = ContextCompat.getColor(context, R.color.text_primary)
    private val formatter = NumberFormat.getNumberInstance(vietnamese).apply { maximumFractionDigits = 1 }
    private val highest = points.maxOf { maxOf(it.thuChi.tongThu.toDouble(), it.thuChi.thuRong.toDouble()) }
        .coerceAtLeast(0.0)
    private val lowest = points.minOf { minOf(it.thuChi.tongThu.toDouble(), it.thuChi.thuRong.toDouble()) }
        .coerceAtMost(0.0)
    private val step = chartStep((highest - lowest) / 4)
    private val firstTick = floor(lowest / step).toInt()
    private val lastTick = ceil(highest / step).toInt()
    private val hasValues = highest > lowest
    private val plotStart = (firstTick..lastTick).maxOf { paint.measureText(amountLabel(it * step)) } + dp(10)
    private val groupWidth = points.maxOf {
        val gross = paint.measureText(amountLabel(it.thuChi.tongThu.toDouble()))
        val net = paint.measureText(amountLabel(it.thuChi.thuRong.toDouble()))
        (maxOf(gross, net) + dp(10)) * 2
    }.coerceAtLeast(dp(96))
    val preferredWidth = ceil(plotStart + groupWidth * points.size + dp(4)).toInt()
    val preferredHeight = (dp(152) + labelSize * 4).roundToInt()

    init {
        contentDescription = "Biểu đồ tổng thu và thu ròng theo thời gian. Xem số tiền từng kỳ trong bảng chi tiết."
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(preferredWidth, widthMeasureSpec),
            resolveSize(preferredHeight, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val top = labelSize + dp(9)
        val bottom = height - labelSize * 2 - dp(13)
        val end = width - dp(4)
        if (bottom <= top || end <= plotStart) return
        val plotHeight = bottom - top
        fun coordinate(amount: Double): Float =
            if (hasValues) bottom - ((amount / step - firstTick) / (lastTick - firstTick) * plotHeight).toFloat()
            else bottom
        val baseline = coordinate(0.0)

        paint.textAlign = Paint.Align.RIGHT
        paint.strokeWidth = dp(1)
        val ticks = if (hasValues) firstTick..lastTick else 0..4
        ticks.forEach { tick ->
            val y = if (hasValues) coordinate(tick * step) else bottom - plotHeight * tick / 4
            paint.color = if (tick == 0) axisColor else gridColor
            canvas.drawLine(plotStart, y, end, y, paint)
            if (hasValues || tick == 0) {
                paint.color = labelColor
                canvas.drawText(amountLabel(tick * step), plotStart - dp(6), y + labelSize * 0.33f, paint)
            }
        }

        val unit = (end - plotStart) / points.size
        val offset = minOf(unit * 0.24f, groupWidth * 0.26f)
        val barWidth = minOf(unit * 0.25f, dp(22))
        paint.textAlign = Paint.Align.CENTER
        points.forEachIndexed { index, point ->
            val middle = plotStart + (index + 0.5f) * unit
            val gross = point.thuChi.tongThu.toDouble()
            val net = point.thuChi.thuRong.toDouble()
            drawBar(canvas, gross, middle - offset, barWidth, coordinate(gross), baseline, grossColor)
            drawBar(canvas, net, middle + offset, barWidth, coordinate(net), baseline, netColor)
            paint.color = labelColor
            val date = point.fromDate
            canvas.drawText("${date.takeLast(2)}/${date.substring(5, 7)}", middle, height - dp(5), paint)
        }
    }

    private fun drawBar(canvas: Canvas, value: Double, x: Float, width: Float, y: Float, baseline: Float, color: Int) {
        if (y != baseline) {
            paint.color = color
            canvas.drawRoundRect(x - width / 2, minOf(y, baseline), x + width / 2, maxOf(y, baseline),
                dp(5), dp(5), paint)
        }
        paint.color = valueColor
        val textY = if (value < 0) y + labelSize + dp(3) else y - dp(4)
        canvas.drawText(amountLabel(value), x, textY, paint)
    }

    private fun amountLabel(value: Double): String {
        val amount = abs(value)
        return when {
            amount >= 1_000_000_000 -> "${formatter.format(value / 1_000_000_000)} tỷ"
            amount >= 1_000_000 -> "${formatter.format(value / 1_000_000)} triệu"
            amount >= 1_000 -> "${formatter.format(value / 1_000)} nghìn"
            else -> formatter.format(value)
        }
    }

    private fun dp(value: Int): Float = value * resources.displayMetrics.density
}

private fun chartStep(range: Double): Double {
    val minimum = range.coerceAtLeast(1.0)
    val base = 10.0.pow(floor(log10(minimum)))
    return listOf(1, 2, 5, 10).first { it * base >= minimum } * base
}

private fun Context.chartDp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
