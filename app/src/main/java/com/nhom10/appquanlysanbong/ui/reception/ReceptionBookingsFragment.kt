package com.nhom10.appquanlysanbong.ui.reception

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.invoices.SettlementFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class ReceptionBookingsFragment : WorkspaceFragment() {
    override val title = "Tra cứu phiếu và khách hàng"
    override val role = Role.RECEPTION

    private var query = ""
    private var customers = false
    private var customerId: String? = null
    private var day: String? = null
    private var status: BookingStatus? = null
    private val shortcutStatus get() = arguments?.getString("booking_status")
    private var page = 1
    private var results: LinearLayout? = null
    private var request: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            query = savedInstanceState.getString("query").orEmpty()
            customers = savedInstanceState.getBoolean("customers")
            customerId = savedInstanceState.getString("customer_id")
            day = savedInstanceState.getString("day")
            status = BookingStatus.entries.firstOrNull { it.name == savedInstanceState.getString("status") }
            page = savedInstanceState.getInt("page", 1)
        } else {
            customerId = arguments?.getString("customer_id")
            status = BookingStatus.entries.firstOrNull { it.name == shortcutStatus }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("query", query)
        outState.putBoolean("customers", customers)
        outState.putString("customer_id", customerId)
        outState.putString("day", day)
        outState.putString("status", status?.name)
        outState.putInt("page", page)
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onPause() {
        request?.cancel()
        super.onPause()
    }

    override fun onDestroyView() {
        results = null
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        val context = requireContext()
        filters(context, listOf("Phiếu đặt sân", "Khách hàng"), if (customers) 1 else 0) {
            val next = it == 1
            if (customers != next) {
                customers = next
                refreshFilters()
            }
        }
        receptionLookup(context, query, if (customers) "Tên, số điện thoại hoặc mã khách" else
            "Mã phiếu, số điện thoại, tên khách hoặc sân",
            onChange = { value ->
                query = value
                page = 1
                load(waitMillis = 350)
            },
            submit = { value ->
                query = value
                page = 1
                load()
            }
        )
        if (!customers) {
            button(day?.let { "Ngày lập ${it.sqlDateLabel()}" } ?: "Chọn ngày lập phiếu") { chooseDate() }
            if (day != null) button("Bỏ lọc ngày") {
                day = null
                refreshFilters()
            }
            customerId?.let { id ->
                valueRow("Khách hàng đang lọc", id)
                button("Bỏ lọc khách hàng") {
                    customerId = null
                    refreshFilters()
                }
            }
            filters(context, listOf("Mọi trạng thái") + BookingStatus.entries.map { it.label },
                (status?.ordinal ?: -1) + 1) {
                status = BookingStatus.entries.getOrNull(it - 1)
                refreshFilters()
            }
        }
        val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        results = panel
        add(panel)
    }

    private fun refreshFilters() {
        page = 1
        render()
        load()
    }

    private fun chooseDate() {
        val today = Calendar.getInstance()
        val date = day?.split('-')?.map(String::toInt)
        DatePickerDialog(requireContext(), { _, year, month, selectedDay ->
            day = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, selectedDay)
            refreshFilters()
        }, date?.get(0) ?: today.get(Calendar.YEAR),
            date?.get(1)?.minus(1) ?: today.get(Calendar.MONTH),
            date?.get(2) ?: today.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun load(waitMillis: Long = 0) {
        request?.cancel()
        val container = results ?: return
        val keyword = query.trim().takeIf(String::isNotEmpty)
        val currentPage = page
        container.removeAllViews()
        WorkspaceContent(container).emptyState("Đang tra cứu…")
        request = viewLifecycleOwner.lifecycleScope.launch {
            if (waitMillis > 0) delay(waitMillis)
            if (customers) {
                val response = ReceptionRepository.customers(keyword, currentPage)
                showPage(container, response, "Không tìm thấy khách hàng phù hợp.") { customer ->
                    recordCard(container.context, customer.hoTen, customer.maKH, Tone.INFO) {
                        valueRow("Số điện thoại", customer.soDienThoai)
                        button("Xem khách hàng", primary = true) {
                            navigator.navigateTo(ReceptionDetailsFragment.customer(customer.maKH))
                        }
                    }
                }
            } else {
                val response = ReceptionRepository.bookings(keyword, day, status?.name, customerId, currentPage)
                showPage(container, response, "Không tìm thấy phiếu phù hợp.") { booking ->
                    val label = BookingStatus.entries.firstOrNull { it.name == booking.trangThai }
                    recordCard(container.context, booking.maDatSan, label?.label ?: booking.trangThai,
                        label?.tone ?: Tone.NEUTRAL) {
                        valueRow("Sân", "${booking.tenSan} · ${booking.tenMon}", icon = R.drawable.ic_status_court)
                        valueRow("Khách hàng", booking.hoTen, icon = R.drawable.ic_person)
                        valueRow("Số điện thoại", booking.soDienThoai)
                        valueRow("Ngày lập", booking.ngayLap.sqlDateTimeLabel(), icon = R.drawable.ic_status_calendar)
                        valueRow("Giờ sử dụng", booking.batDauDat.sqlDateTimeLabel(), icon = R.drawable.ic_status_clock)
                        val openDetail = { navigator.navigateTo(ReceptionDetailsFragment.booking(booking.maDatSan)) }
                        val workflow = label.takeIf { booking.trangThai == shortcutStatus }
                        when (workflow) {
                            BookingStatus.DANG_SU_DUNG -> actionRow("Ghi dịch vụ", {
                                navigator.navigateTo(ReceptionChargesFragment.forBooking(booking.maDatSan))
                            }, "Xem chi tiết", onSecondary = openDetail)
                            BookingStatus.CHO_TAT_TOAN -> actionRow("Mở hóa đơn", {
                                navigator.navigateTo(SettlementFragment.forBooking(booking.maDatSan))
                            }, "Xem chi tiết", onSecondary = openDetail)
                            else -> button("Xem chi tiết phiếu", primary = true, action = openDetail)
                        }
                    }
                }
            }
        }
    }

    private fun <T> showPage(container: LinearLayout, result: AuthResult<ReceptionPage<T>>,
        emptyMessage: String, show: WorkspaceContent.(T) -> Unit) {
        if (results !== container) return
        container.removeAllViews()
        WorkspaceContent(container).apply {
            when (result) {
                is AuthResult.Failure -> {
                    notice(result.message, Tone.DANGER)
                    button("Thử lại") { load() }
                }
                is AuthResult.Success -> {
                    val data = result.data
                    if (data == null) {
                        notice(AuthRepository.invalidResponse().message, Tone.DANGER)
                        button("Thử lại") { load() }
                        return
                    }
                    if (data.items.isEmpty()) emptyState(emptyMessage)
                    data.items.forEach { show(it) }
                    receptionPageNavigation(data.page, data.hasMore) {
                        page = it
                        load()
                    }
                }
            }
        }
    }

    companion object {
        fun forCustomer(id: String) = ReceptionBookingsFragment().apply {
            arguments = Bundle().apply { putString("customer_id", id) }
        }

        internal fun forStatus(status: BookingStatus) = ReceptionBookingsFragment().apply {
            arguments = Bundle().apply { putString("booking_status", status.name) }
        }
    }
}
