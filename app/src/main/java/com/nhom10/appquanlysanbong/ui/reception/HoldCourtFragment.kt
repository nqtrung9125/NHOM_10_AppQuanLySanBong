package com.nhom10.appquanlysanbong.ui.reception

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionCourtList
import com.nhom10.appquanlysanbong.data.remote.ReceptionCustomer
import com.nhom10.appquanlysanbong.data.remote.ReceptionHoldQuote
import com.nhom10.appquanlysanbong.data.remote.ReceptionHoldRequest
import com.nhom10.appquanlysanbong.data.remote.ReceptionQuoteRequest
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class HoldCourtFragment : WorkspaceFragment() {
    override val title = "Giữ sân hộ khách"
    override val role = Role.RECEPTION

    private var customer: ReceptionCustomer? = null
    private var query = ""
    private var customerPage = 1
    private var results: LinearLayout? = null
    private var search: Job? = null
    private var request: Job? = null

    private var catalog: ReceptionCourtList? = null
    private var sport: String? = null
    private var courtType: String? = null
    private var court: String? = null
    private var day: String? = null
    private var start: String? = null
    private var end: String? = null
    private var quote: ReceptionHoldQuote? = null
    private var busy: String? = null
    private var error: String? = null
    private var holdPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = savedInstanceState ?: return
        customer = saved.getString("customer_id")?.let {
            ReceptionCustomer(it, saved.getString("customer_name").orEmpty(), saved.getString("customer_phone").orEmpty())
        }
        query = saved.getString("query").orEmpty()
        customerPage = saved.getInt("customer_page", 1)
        sport = saved.getString("sport")
        courtType = saved.getString("type")
        court = saved.getString("court")
        day = saved.getString("day")
        start = saved.getString("start")
        end = saved.getString("end")
        holdPending = saved.getBoolean("hold_pending")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("customer_id", customer?.maKH)
        outState.putString("customer_name", customer?.hoTen)
        outState.putString("customer_phone", customer?.soDienThoai)
        outState.putString("query", query)
        outState.putInt("customer_page", customerPage)
        outState.putString("sport", sport)
        outState.putString("type", courtType)
        outState.putString("court", court)
        outState.putString("day", day)
        outState.putString("start", start)
        outState.putString("end", end)
        outState.putBoolean("hold_pending", holdPending)
    }

    override fun onResume() {
        super.onResume()
        when {
            holdPending -> {
                holdPending = false
                quote = null
                error = "Chưa xác nhận được kết quả giữ sân. Hãy kiểm tra Tra cứu phiếu trước khi thử lại."
                render()
            }
            customer == null -> searchCustomers()
            catalog == null -> loadCatalog()
            else -> render()
        }
    }

    override fun onPause() {
        search?.cancel()
        request?.cancel()
        busy = null
        super.onPause()
    }

    override fun onDestroyView() {
        results = null
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        results = null
        val current = busy
        if (current != null) {
            emptyState(current)
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        val selectedCustomer = customer
        if (selectedCustomer == null) {
            customerSearch()
            return
        }

        valueRow("Khách hàng", "${selectedCustomer.hoTen} · ${selectedCustomer.soDienThoai}")
        button("Chọn khách khác") {
            customer = null
            quote = null
            error = null
            render()
            searchCustomers()
        }
        val courts = catalog
        if (courts == null) {
            button("Tải danh mục sân") { loadCatalog() }
            return
        }
        showSlot(courts, selectedCustomer.maKH)
    }

    private fun WorkspaceContent.customerSearch() {
        val context = requireContext()
        receptionLookup(context, query, "Nhập họ tên hoặc số điện thoại",
            onChange = {
                query = it
                customerPage = 1
                searchCustomers(waitMillis = 350)
            },
            submit = {
                query = it
                customerPage = 1
                searchCustomers()
            }
        )
        val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        results = panel
        add(panel)
    }

    private fun searchCustomers(waitMillis: Long = 0) {
        search?.cancel()
        val panel = results ?: return
        val keyword = query.trim()
        val page = customerPage
        panel.removeAllViews()
        val ui = WorkspaceContent(panel)
        if (keyword.isEmpty()) {
            ui.emptyState("Nhập họ tên hoặc số điện thoại của khách.")
            return
        }
        ui.emptyState("Đang tìm khách hàng…")
        search = viewLifecycleOwner.lifecycleScope.launch {
            if (waitMillis > 0) delay(waitMillis)
            val response = ReceptionRepository.customers(keyword, page)
            if (results !== panel) return@launch
            panel.removeAllViews()
            ui.apply {
                when (response) {
                    is AuthResult.Failure -> {
                        notice(response.message, Tone.DANGER)
                        button("Thử lại") { searchCustomers() }
                    }
                    is AuthResult.Success -> {
                        val data = response.data
                        if (data == null) {
                            notice(AuthRepository.invalidResponse().message, Tone.DANGER)
                            button("Thử lại") { searchCustomers() }
                            return@launch
                        }
                        if (data.items.isEmpty())
                            emptyState("Không tìm thấy khách hàng. Cần có hồ sơ khách trước khi giữ sân.")
                        data.items.forEach { person ->
                            recordCard(panel.context, person.hoTen, person.maKH, Tone.INFO) {
                                valueRow("Số điện thoại", person.soDienThoai)
                                button("Chọn khách này") {
                                    customer = person
                                    quote = null
                                    if (catalog == null) loadCatalog() else render()
                                }
                            }
                        }
                        receptionPageNavigation(data.page, data.hasMore) {
                            customerPage = it
                            searchCustomers()
                        }
                    }
                }
            }
        }
    }

    private fun WorkspaceContent.showSlot(data: ReceptionCourtList, customerId: String) {
        val open = data.items.filter { it.trangThaiVanHanh == "SAN_SANG" }
        if (open.isEmpty()) {
            emptyState("Chưa có sân nhận đặt lịch.")
            button("Tải lại danh mục") { loadCatalog() }
            return
        }
        val sports = open.distinctBy { it.maMon }
        val selectedSport = sports.firstOrNull { it.maMon == sport }
        val sportCourts = open.filter { it.maMon == sport }
        val types = sportCourts.distinctBy { it.maLoaiSan }
        val options = sportCourts.filter { courtType == null || it.maLoaiSan == courtType }
        val selectedCourt = options.firstOrNull { it.maSan == court }
        button(selectedSport?.tenMon ?: "Chọn môn thể thao") {
            choose("Chọn môn thể thao", sports.map { it.tenMon }) {
                sport = sports[it].maMon
                courtType = null
                court = null
                changed()
            }
        }
        if (types.isNotEmpty()) {
            val currentType = types.firstOrNull { it.maLoaiSan == courtType }
            button(currentType?.tenLoaiSan ?: "Mọi loại sân") {
                choose("Loại sân", listOf("Mọi loại sân") + types.map {
                    "${it.tenLoaiSan} · ${it.soNguoiMoiBen} người mỗi bên"
                }) {
                    courtType = types.getOrNull(it - 1)?.maLoaiSan
                    if (courtType != null && sportCourts.none { s -> s.maSan == court && s.maLoaiSan == courtType }) court = null
                    changed()
                }
            }
        }
        if (options.isNotEmpty()) {
            button(selectedCourt?.tenSan ?: "Chọn sân") {
                choose("Chọn sân", options.map { "${it.tenSan} · ${it.tenLoaiSan}" }) {
                    court = options[it].maSan
                    changed()
                }
            }
        }
        button(day?.let { "Ngày chơi ${it.sqlDateLabel()}" } ?: "Chọn ngày chơi") { chooseDay(data) }
        button(start?.let { "Bắt đầu ${it.take(5)}" } ?: "Chọn giờ bắt đầu") {
            chooseTime(start, 8) {
                start = it
                changed()
            }
        }
        button(end?.let { "Kết thúc ${it.take(5)}" } ?: "Chọn giờ kết thúc") {
            chooseTime(end, 9) {
                end = it
                changed()
            }
        }
        val chosenDay = day
        val from = start
        val until = end
        if (selectedCourt == null || chosenDay == null || from == null || until == null) return
        if (from >= until) {
            notice("Giờ kết thúc phải sau giờ bắt đầu trong cùng ngày.")
            return
        }

        val slot = ReceptionQuoteRequest(customerId, selectedCourt.maSan, chosenDay, from, until)
        button("Kiểm tra sân trống và báo giá", primary = quote == null) { loadQuote(slot) }
        quote?.let { price ->
            card("Báo giá đã kiểm tra") {
                valueRow("Sân", price.tenSan)
                valueRow("Tiền thuê", price.tienSanDaChot.vnd())
                valueRow("Tiền cọc 30%", price.tienCocYeuCau.vnd())
                paragraph("Hạn giữ được tính từ khi Backend tạo phiếu, tối đa 15 phút và đến trước hoặc đúng giờ bắt đầu.")
                button("Xác nhận giữ sân", primary = true) { hold(slot, price) }
            }
        }
    }

    private fun choose(title: String, labels: List<String>, select: (Int) -> Unit) {
        AlertDialog.Builder(requireContext()).setTitle(title)
            .setItems(labels.toTypedArray()) { _, index -> select(index) }.show()
    }

    private fun chooseDay(data: ReceptionCourtList) {
        val dayParts = (day ?: ReceptionTime(data.clock).today()).split('-').map(String::toInt)
        DatePickerDialog(requireContext(), { _, year, month, date ->
            day = String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, date)
            changed()
        }, dayParts[0], dayParts[1] - 1, dayParts[2]).show()
    }

    private fun chooseTime(value: String?, defaultHour: Int, select: (String) -> Unit) {
        TimePickerDialog(requireContext(), { _, hour, minute ->
            select(String.format(Locale.ROOT, "%02d:%02d:00", hour, minute))
        }, value?.substring(0, 2)?.toInt() ?: defaultHour,
            value?.substring(3, 5)?.toInt() ?: 0, true).show()
    }

    private fun changed() {
        quote = null
        error = null
        render()
    }

    private fun loadCatalog() = submit("Đang tải danh mục sân…", ReceptionRepository::courts) {
        catalog = it
    }

    private fun loadQuote(slot: ReceptionQuoteRequest) {
        quote = null
        submit("Đang kiểm tra sân và tính giá…", { ReceptionRepository.quote(slot) }) { quote = it }
    }

    private fun hold(slot: ReceptionQuoteRequest, price: ReceptionHoldQuote) {
        if (busy != null) return
        holdPending = true
        submit("Đang yêu cầu Backend giữ sân…", {
            ReceptionRepository.hold(ReceptionHoldRequest(slot, price.tienSanDaChot, price.tienCocYeuCau))
        }) { status ->
            holdPending = false
            parentFragmentManager.popBackStack()
            navigator.navigateTo(CounterHoldDetailsFragment.forCode(status.maDatSan))
        }
    }

    private fun <T> submit(message: String, call: suspend () -> AuthResult<T>, success: (T) -> Unit) {
        if (busy != null) return
        busy = message
        error = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            val response = call()
            busy = null
            when (response) {
                is AuthResult.Success -> {
                    val data = response.data
                    if (data != null) success(data) else error = AuthRepository.invalidResponse().message
                }
                is AuthResult.Failure -> {
                    val uncertain = holdPending && response.code in
                        setOf("NETWORK", "TIMEOUT", "INVALID_RESPONSE", "SERVER_ERROR")
                    error = if (uncertain) "${response.message} Hãy kiểm tra Tra cứu phiếu trước khi gửi lại."
                        else response.message
                }
            }
            if (holdPending) {
                holdPending = false
                quote = null
            }
            render()
        }
    }
}
