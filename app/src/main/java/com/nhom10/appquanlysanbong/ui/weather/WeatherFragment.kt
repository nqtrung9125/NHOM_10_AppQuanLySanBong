package com.nhom10.appquanlysanbong.ui.weather

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.gson.Gson
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerBookingRepository
import com.nhom10.appquanlysanbong.data.remote.toReservation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import com.nhom10.appquanlysanbong.data.booking.Reservation
import com.nhom10.appquanlysanbong.data.booking.ReservationState
import com.nhom10.appquanlysanbong.data.booking.ScheduleDays
import com.nhom10.appquanlysanbong.databinding.FragmentWeatherBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.tintBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** KH-17 Dự báo thời tiết 7 ngày thực tế ở Đà Nẵng qua Open-Meteo API. */
class WeatherFragment : Fragment(R.layout.fragment_weather) {

    private var _binding: FragmentWeatherBinding? = null
    private val binding get() = _binding!!

    private var weatherRequest: Job? = null
    private var selectedDayIndex = 0
    private val days = (0..6).map { ScheduleDays.date(it) }
    private val dayViews = mutableListOf<TextView>()

    private data class HourlySlot(
        val time: String,
        val temp: String,
        val rainChance: Int,
        val isAlert: Boolean
    )

    private val slots = mutableListOf<HourlySlot>()
    private var activeBookingForAlert: Reservation? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentWeatherBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Thời tiết sân thể thao"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        BottomNav.setup(binding.bottomNav, NavTab.HOME, navigator)

        buildDayTabs()
        updateLocationDate()
        fetchDaNangWeather()

        binding.btnViewReschedule.setOnClickListener {
            activeBookingForAlert?.let { navigator.navigateTo(RescheduleFragment.newInstance(it.id)) }
        }
    }

    private fun buildDayTabs() {
        binding.llWeatherDays.removeAllViews()
        dayViews.clear()

        days.forEachIndexed { idx, dayStr ->
            val cal = ScheduleDays.calendar(dayStr)
            val weekday = cal.get(Calendar.DAY_OF_WEEK)
            val weekdayLabel = if (idx == 0) "Hôm nay" else if (idx == 1) "Ngày mai" else if (weekday == Calendar.SUNDAY) "CN" else "T$weekday"
            val dayNum = dayStr.takeLast(2)

            val tv = TextView(requireContext()).apply {
                text = "$weekdayLabel $dayNum"
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(8), dp(14), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) marginStart = dp(6)
                }
            }

            tv.setOnClickListener {
                selectedDayIndex = idx
                renderDayTabs()
                updateLocationDate()
                fetchDaNangWeather()
            }

            binding.llWeatherDays.addView(tv)
            dayViews.add(tv)
        }
        renderDayTabs()
    }

    private fun renderDayTabs() {
        val ctx = requireContext()
        dayViews.forEachIndexed { idx, tv ->
            val selected = idx == selectedDayIndex
            tv.setBackgroundResource(R.drawable.bg_pill)
            if (selected) {
                tv.tintBackground(R.color.brand)
                tv.setTextColor(ContextCompat.getColor(ctx, android.R.color.white))
                tv.setTypeface(null, Typeface.BOLD)
            } else {
                tv.tintBackground(null)
                tv.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                tv.setTypeface(null, Typeface.NORMAL)
            }
        }
    }

    private fun updateLocationDate() {
        val dayStr = days[selectedDayIndex]
        val cal = ScheduleDays.calendar(dayStr)
        val sdf = SimpleDateFormat("EEEE, dd/MM/yyyy", Locale.forLanguageTag("vi-VN"))
        binding.tvLocationDate.text = "Đà Nẵng · ${sdf.format(cal.time)}"
    }

    private fun fetchDaNangWeather() {
        weatherRequest?.cancel()
        clearForecast("Đang tải dự báo…")
        weatherRequest = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    val url = URL("https://api.open-meteo.com/v1/forecast?latitude=16.0470&longitude=108.2062&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&hourly=temperature_2m,precipitation_probability,weather_code&timezone=Asia%2FHo_Chi_Minh")
                    val conn = url.openConnection() as HttpURLConnection
                    try {
                        conn.connectTimeout = 8000
                        conn.readTimeout = 8000
                        conn.inputStream.bufferedReader().use { Gson().fromJson(it, Map::class.java) }
                    } finally {
                        conn.disconnect()
                    }
                }

                if (_binding == null || !isAdded) return@launch

                @Suppress("UNCHECKED_CAST")
                val current = data["current"] as? Map<String, Any>
                @Suppress("UNCHECKED_CAST")
                val hourly = data["hourly"] as? Map<String, Any>

                if (current != null && selectedDayIndex == 0) {
                    val temp = (current["temperature_2m"] as? Number)?.toDouble()
                    val humidity = (current["relative_humidity_2m"] as? Number)?.toInt()
                    val wind = (current["wind_speed_10m"] as? Number)?.toDouble()
                    val weatherCode = (current["weather_code"] as? Number)?.toInt()

                    binding.tvCurrentTemp.text = temp?.let { "${it.toInt()}°C" } ?: "—"
                    binding.tvHumidityPercent.text = humidity?.let { "$it%" } ?: "—"
                    binding.tvWindSpeed.text = wind?.let { "${it.toInt()} km/h" } ?: "—"
                    binding.tvWeatherDesc.text = weatherCode?.let(::getWeatherDesc) ?: "—"
                }

                if (hourly == null) {
                    clearForecast("Không có dữ liệu dự báo theo giờ.")
                    return@launch
                }
                run {
                    @Suppress("UNCHECKED_CAST")
                    val times = hourly["time"] as? List<String>
                    @Suppress("UNCHECKED_CAST")
                    val temps = hourly["temperature_2m"] as? List<Number>
                    @Suppress("UNCHECKED_CAST")
                    val rains = hourly["precipitation_probability"] as? List<Number>
                    @Suppress("UNCHECKED_CAST")
                    val codes = hourly["weather_code"] as? List<Number>

                    if (times != null && temps != null && rains != null) {
                        slots.clear()
                        val rainByHour = mutableMapOf<String, Int>()
                        val targetDateStr = days[selectedDayIndex]

                        var dayAvgTemp = 0.0
                        var dayAvgCount = 0

                        for (i in times.indices) {
                            val timeStr = times[i]
                            if (timeStr.startsWith(targetDateStr)) {
                                val hourStr = timeStr.substringAfter('T').take(2)
                                val t = temps.getOrNull(i)?.toInt() ?: continue
                                val r = rains.getOrNull(i)?.toInt() ?: continue
                                dayAvgTemp += t
                                dayAvgCount++

                                rainByHour[timeStr.substringAfter('T')] = r

                                // Lấy 6 khung giờ tiêu biểu (08:00, 10:00, 14:00, 16:00, 18:00, 20:00)
                                if (hourStr in setOf("08", "10", "14", "16", "18", "20")) {
                                    slots.add(HourlySlot("$hourStr:00", "$t°", r, r >= 60))
                                }
                            }
                        }

                        if (selectedDayIndex > 0 && dayAvgCount > 0) {
                            val avgT = (dayAvgTemp / dayAvgCount).toInt()
                            binding.tvCurrentTemp.text = "$avgT°C"
                            val repCode = codes?.getOrNull(selectedDayIndex * 24 + 14)?.toInt()
                            binding.tvWeatherDesc.text = repCode?.let(::getWeatherDesc) ?: "—"
                        }

                        binding.tvRainPercent.text = rainByHour.values.maxOrNull()?.let { "$it%" } ?: "—"
                        binding.tvNiceHoursNote.text = ""
                        renderHourlySlots()

                        checkRainAlertForBookings(targetDateStr, rainByHour)
                    } else {
                        clearForecast("Dữ liệu dự báo theo giờ chưa đầy đủ.")
                    }
                }

            } catch (ex: CancellationException) {
                throw ex
            } catch (_: Exception) {
                if (_binding != null) clearForecast("Không tải được dự báo thời tiết.")
            }
        }
    }

    private fun clearForecast(message: String) {
        slots.clear()
        renderHourlySlots()
        activeBookingForAlert = null
        binding.cardRainAlert.visibility = View.GONE
        binding.tvCurrentTemp.text = "—"
        binding.tvWeatherDesc.text = message
        binding.tvRainPercent.text = "—"
        binding.tvWindSpeed.text = "—"
        binding.tvHumidityPercent.text = "—"
        binding.tvNiceHoursNote.text = ""
    }

    private suspend fun checkRainAlertForBookings(day: String, rainByHour: Map<String, Int>) {
        if (rainByHour.values.none { it >= 60 }) return
        val result = CustomerBookingRepository.myBookings()
        if (_binding == null || days[selectedDayIndex] != day) return
        if (result is AuthResult.Failure) {
            binding.tvNiceHoursNote.text = result.message
            return
        }
        val bookings = (result as? AuthResult.Success)?.data.orEmpty().map { it.toReservation() }
        for (booking in bookings) {
            if (booking.day != day || booking.state !in setOf(ReservationState.PAID, ReservationState.HELD)) continue
            val rain = rainByHour.filterKeys {
                it.substringBefore(':').toInt() >= booking.start &&
                    it.substringBefore(':').toInt() <= booking.end &&
                    it < booking.endTime
            }.values.maxOrNull() ?: continue
            if (rain < 60) continue
            activeBookingForAlert = booking
            binding.cardRainAlert.visibility = View.VISIBLE
            binding.tvAlertRainBadge.text = "Mưa $rain%"
            binding.tvAlertBookingInfo.text = "${booking.courtName} · ${booking.dateLabel} · ${booking.timeLabel}"
            break
        }
    }

    private fun getWeatherDesc(code: Int): String = when (code) {
        0 -> "Quang mây · Nắng ấm"
        1, 2, 3 -> "Ít mây · Mây rải rác"
        45, 48 -> "Có sương mù"
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> "Mưa rào rải rác"
        95, 96, 99 -> "Mưa dông lớn"
        else -> "Nhiều mây"
    }

    private fun renderHourlySlots() {
        binding.llHourlyWeather.removeAllViews()
        val ctx = requireContext()
        val alertRed = Color.parseColor("#DC2626")
        val normalRain = ContextCompat.getColor(ctx, R.color.brand)

        slots.forEachIndexed { index, slot ->
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = ContextCompat.getDrawable(
                    ctx,
                    if (slot.isAlert) R.drawable.bg_outline else R.drawable.bg_card
                )
                layoutParams = LinearLayout.LayoutParams(dp(74), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (index > 0) marginStart = dp(8)
                }
            }

            card.addView(TextView(ctx).apply {
                text = slot.time
                textSize = 12f
                setTextColor(if (slot.isAlert) alertRed else ContextCompat.getColor(ctx, R.color.text_muted))
            })

            card.addView(TextView(ctx).apply {
                text = if (slot.rainChance >= 50) "🌧" else if (slot.rainChance >= 20) "⛅" else "☀️"
                textSize = 20f
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(4))
            })

            card.addView(TextView(ctx).apply {
                text = slot.temp
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
            })

            card.addView(TextView(ctx).apply {
                text = "${slot.rainChance}%"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (slot.isAlert) alertRed else normalRain)
            })

            binding.llHourlyWeather.addView(card)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        dayViews.clear()
        _binding = null
        super.onDestroyView()
    }
}
