package com.nhom10.appquanlysanbong.ui.admin

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AdminCourtRepository
import com.nhom10.appquanlysanbong.data.remote.AdminPrice
import com.nhom10.appquanlysanbong.data.remote.AdminPriceRepository
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CourtTypeItem
import com.nhom10.appquanlysanbong.data.remote.CourtTypeRepository
import com.nhom10.appquanlysanbong.data.remote.PricePreview
import com.nhom10.appquanlysanbong.data.remote.ReceptionCourt
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.remote.SavePrice
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.sqlDateLabel
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class AdminPricesFragment : WorkspaceFragment() {
    override val title = "Bảng giá theo loại sân"
    override val role = Role.ADMIN
    private enum class Mode { LIST, DETAIL, EDIT, CREATE, END, REPLACE, PREVIEW }

    private val dayTypes = listOf("THUONG" to "Ngày thường", "CUOI_TUAN" to "Cuối tuần", "LE" to "Ngày lễ")
    private val statuses = listOf("SAP_AP_DUNG" to "Sắp áp dụng", "DANG_AP_DUNG" to "Đang áp dụng", "HET_HIEU_LUC" to "Hết hiệu lực")
    private var mode = Mode.LIST
    private var sports: List<ReceptionSport>? = null
    private var types: List<CourtTypeItem>? = null
    private var courts: List<ReceptionCourt> = emptyList()
    private var page = 1
    private var result: ReceptionPage<AdminPrice>? = null
    private var selection: AdminPrice? = null
    private var keyword = ""
    private var filterSport: String? = null
    private var filterType: String? = null
    private var filterDay: String? = null
    private var filterStatus: String? = null
    private var filterDate: String? = null
    private var sport: String? = null
    private var type: String? = null
    private var dayType = "THUONG"
    private var from = "05:00:00"
    private var to = "06:00:00"
    private var begins: String? = null
    private var ends: String? = null
    private var amount = ""
    private var court: String? = null
    private var quote: Long? = null
    private var busy = false
    private var error: String? = null
    private var message: String? = null
    private var job: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        filterType = if (savedInstanceState == null) arguments?.getString("type") else savedInstanceState.getString("type")
        filterSport = savedInstanceState?.getString("sport")
        filterDay = savedInstanceState?.getString("day")
        filterStatus = savedInstanceState?.getString("status")
        filterDate = savedInstanceState?.getString("date")
        keyword = savedInstanceState?.getString("q").orEmpty()
        page = savedInstanceState?.getInt("page", 1) ?: 1
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("type", filterType)
        outState.putString("sport", filterSport)
        outState.putString("day", filterDay)
        outState.putString("status", filterStatus)
        outState.putString("date", filterDate)
        outState.putString("q", keyword)
        outState.putInt("page", page)
    }

    override fun onResume() {
        super.onResume()
        if (mode == Mode.LIST) loadList()
        else if (mode == Mode.DETAIL) selection?.let { open(it.maGia) }
        else render()
    }

    override fun onPause() {
        job?.cancel()
        busy = false
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        if (busy) {
            emptyState("Đang xử lý bảng giá…")
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        message?.let { notice(it, Tone.SUCCESS) }
        if (mode != Mode.LIST) button("Về danh sách bảng giá") {
            mode = Mode.LIST
            loadList()
        }
        when (mode) {
            Mode.LIST -> showList()
            Mode.DETAIL -> selection?.let { showDetail(it) }
            Mode.CREATE, Mode.EDIT -> rateForm()
            Mode.END, Mode.REPLACE -> effectiveForm()
            Mode.PREVIEW -> previewForm()
        }
    }

    private fun WorkspaceContent.showList() {
        val field = input("Mã giá hoặc tên loại sân", keyword)
        button("Tìm khung giá") {
            keyword = field.text.toString().trim()
            changeFilter()
        }
        button("Tải lại") { loadList() }
        val sportOptions = sports.orEmpty().map { it.maMon to it.tenMon }
        val typeOptions = types.orEmpty().filter { filterSport == null || it.maMon == filterSport }
            .map { it.maLoaiSan to "${it.tenMon} · ${it.tenLoaiSan}" }
        selector("Môn", sportOptions, filterSport, true) {
            filterSport = it
            filterType = null
            changeFilter()
        }
        selector("Loại sân", typeOptions, filterType, true) { filterType = it; changeFilter() }
        selector("Loại ngày", dayTypes, filterDay, true) { filterDay = it; changeFilter() }
        selector("Hiệu lực", statuses, filterStatus, true) { filterStatus = it; changeFilter() }
        dateButton("Ngày nằm trong hiệu lực", filterDate) { filterDate = it; changeFilter() }
        if (filterDate != null) button("Bỏ lọc theo ngày") { filterDate = null; changeFilter() }
        if (types.orEmpty().isNotEmpty()) button("Thêm khung giá", primary = true) { startForm(null) }
        button("Xem trước tiền thuê") {
            begins = null
            quote = null
            remote {
                courts = receive(AdminCourtRepository.list())?.items.orEmpty()
                mode = Mode.PREVIEW
            }
        }
        val rows = result ?: return
        if (rows.items.isEmpty()) emptyState("Chưa có khung giá phù hợp.")
        rows.items.forEach { row ->
            card("${row.tenMon} · ${row.tenLoaiSan}") {
                summary(row)
                button("Xem chi tiết") { open(row.maGia) }
            }
        }
        receptionPageNavigation(rows.page, rows.hasMore) { page = it; loadList(); scrollToTop() }
    }

    private fun WorkspaceContent.summary(row: AdminPrice) {
        valueRow("Mã giá", row.maGia)
        valueRow("Loại ngày", label(dayTypes, row.loaiNgay))
        valueRow("Khung giờ", "${row.gioBatDau}–${row.gioKetThuc}")
        valueRow("Đơn giá", "${row.donGiaGio.vnd()}/giờ")
        valueRow("Hiệu lực", "${row.hieuLucTu.sqlDateLabel()} → ${row.hieuLucDen?.sqlDateLabel() ?: "Không giới hạn"}")
        valueRow("Trạng thái theo ngày SQL", label(statuses, row.trangThai))
    }

    private fun WorkspaceContent.showDetail(row: AdminPrice) {
        card("${row.tenMon} · ${row.tenLoaiSan}") { summary(row) }
        if (row.trangThai == "SAP_AP_DUNG") button("Sửa giá tương lai") { startForm(row) }
        if (row.loaiNgay != "LE" && row.trangThai != "HET_HIEU_LUC") {
            button("Kết thúc hiệu lực") { ends = null; mode = Mode.END; render() }
            if (row.trangThai == "DANG_AP_DUNG") button("Thay giá từ ngày mới") {
                begins = null
                amount = row.donGiaGio.toString()
                mode = Mode.REPLACE
                render()
            }
        }
    }

    private fun startForm(row: AdminPrice?) {
        selection = row
        sport = row?.maMon ?: filterSport ?: types.orEmpty().firstOrNull { it.maLoaiSan == filterType }?.maMon
        type = row?.maLoaiSan ?: filterType
        dayType = row?.loaiNgay ?: "THUONG"
        from = row?.gioBatDau ?: "05:00:00"
        to = row?.gioKetThuc ?: "06:00:00"
        amount = row?.donGiaGio?.toString().orEmpty()
        begins = row?.hieuLucTu
        ends = row?.hieuLucDen
        mode = if (row == null) Mode.CREATE else Mode.EDIT
        render()
    }

    private fun WorkspaceContent.rateForm() {
        selector("Môn", sports.orEmpty().map { it.maMon to it.tenMon }, sport, false) {
            if (sport != it) type = null
            sport = it
            render()
        }
        selector("Loại sân", types.orEmpty().filter { it.maMon == sport }.map { it.maLoaiSan to it.tenLoaiSan },
            type, false) { type = it; render() }
        selector("Loại ngày", dayTypes, dayType, false) {
            dayType = it ?: return@selector
            if (dayType == "LE") ends = begins
            render()
        }
        times()
        amountField()
        dateButton("Bắt đầu hiệu lực", begins) {
            begins = it
            if (dayType == "LE") ends = it
            render()
        }
        if (dayType == "LE") paragraph("Giá ngày lễ áp dụng đúng ngày bắt đầu.")
        else {
            dateButton("Kết thúc hiệu lực", ends) { ends = it; render() }
            button("Không giới hạn ngày kết thúc") { ends = null; render() }
        }
        button("Lưu khung giá", primary = true) {
            val code = type
            val day = begins
            val price = amount.toLongOrNull()
            if (code == null || day == null || price == null || price <= 0 || from >= to) {
                error = "Chọn loại sân, ngày bắt đầu, giờ hợp lệ và đơn giá dương."
                render()
                return@button
            }
            confirm("Xác nhận lưu khung giá", "Áp dụng cấu hình mới cho các lượt được tính giá theo khung này?") {
                remote {
                    applySaved(receive(AdminPriceRepository.save(selection?.maGia,
                        SavePrice(code, dayType, from, to, price, day, ends))))
                }
            }
        }
    }

    private fun WorkspaceContent.effectiveForm() {
        val row = selection ?: return
        card("Khung giá hiện tại") { summary(row) }
        val replacing = mode == Mode.REPLACE
        if (replacing) {
            dateButton("Ngày áp dụng giá mới", begins) { begins = it; render() }
            amountField()
            paragraph("Giá cũ kết thúc vào ngày ngay trước ngày áp dụng giá mới.")
        } else dateButton("Ngày cuối cùng áp dụng", ends) { ends = it; render() }
        button("Xác nhận thay đổi", primary = true) {
            val selectedDate = if (replacing) begins else ends
            val newAmount = amount.toLongOrNull()
            if (selectedDate == null || replacing && (newAmount == null || newAmount <= 0)) {
                error = "Chọn ngày hiệu lực và nhập đơn giá mới nếu thay giá."
                render()
                return@button
            }
            confirm("Xác nhận", if (replacing) "Kết thúc giá cũ và tạo giá mới trong cùng giao dịch?"
                else "Kết thúc hiệu lực giá này sau ngày đã chọn?") {
                remote {
                    val response = if (replacing) AdminPriceRepository.replace(row.maGia, selectedDate, requireNotNull(newAmount))
                        else AdminPriceRepository.end(row.maGia, selectedDate)
                    applySaved(receive(response))
                }
            }
        }
    }

    private fun WorkspaceContent.previewForm() {
        if (courts.isEmpty()) emptyState("Chưa có sân để xem trước giá.")
        selector("Sân", courts.map { it.maSan to "${it.tenSan} · ${it.tenLoaiSan}" }, court, false) {
            court = it
            quote = null
            render()
        }
        dateButton("Ngày thuê", begins) { begins = it; quote = null; render() }
        times()
        quote?.let { valueRow("Tiền sân", it.vnd(), emphasized = true) }
        button("Tính giá thuê", primary = true) {
            val id = court
            val day = begins
            if (id == null || day == null || from >= to) {
                error = "Chọn sân, ngày và khung giờ hợp lệ."
                render()
                return@button
            }
            remote { quote = receive(AdminPriceRepository.preview(PricePreview(id, day, from, to)))?.tienSan }
        }
    }

    private fun WorkspaceContent.amountField() {
        input("Đơn giá mỗi giờ (đ)", amount, numeric = true).doAfterTextChanged { amount = it?.toString().orEmpty() }
    }

    private fun WorkspaceContent.times() {
        timeButton("Bắt đầu", from) { from = it; quote = null; render() }
        timeButton("Kết thúc", to) { to = it; quote = null; render() }
    }

    private fun WorkspaceContent.selector(title: String, items: List<Pair<String, String>>, code: String?,
                                           all: Boolean, select: (String?) -> Unit) {
        val choices: List<Pair<String?, String>> = if (all) listOf(null to "Tất cả") + items else items
        button("$title · ${choices.firstOrNull { it.first == code }?.second ?: "Chọn"}") {
            if (choices.isEmpty()) return@button
            AlertDialog.Builder(requireContext()).setTitle(title)
                .setItems(choices.map { it.second }.toTypedArray()) { _, i -> select(choices[i].first) }
                .setNegativeButton("Quay lại", null).show()
        }
    }

    private fun WorkspaceContent.dateButton(title: String, value: String?, select: (String) -> Unit) {
        button("$title · ${value?.sqlDateLabel() ?: "Chọn ngày"}") {
            val now = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"))
            val parts = value?.split('-')?.mapNotNull(String::toIntOrNull)
            DatePickerDialog(requireContext(), { _, year, month, day ->
                select(String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, day))
            }, parts?.getOrNull(0) ?: now.get(Calendar.YEAR),
                parts?.getOrNull(1)?.minus(1) ?: now.get(Calendar.MONTH),
                parts?.getOrNull(2) ?: now.get(Calendar.DAY_OF_MONTH)).show()
        }
    }

    private fun WorkspaceContent.timeButton(title: String, value: String, select: (String) -> Unit) {
        button("$title · $value") {
            TimePickerDialog(requireContext(), { _, hour, minute ->
                select(String.format(Locale.ROOT, "%02d:%02d:00", hour, minute))
            }, value.take(2).toInt(), value.substring(3, 5).toInt(), true).show()
        }
    }

    private fun applySaved(row: AdminPrice?) {
        if (row == null) return
        selection = row
        mode = Mode.DETAIL
        message = "Đã lưu thay đổi bảng giá."
    }

    private fun open(id: String) = remote {
        receive(AdminPriceRepository.detail(id))?.let { selection = it; mode = Mode.DETAIL }
    }

    private fun changeFilter() {
        page = 1
        loadList()
    }

    private fun loadList() = remote {
        if (sports == null) sports = receive(SportCatalogRepository.sports())
        if (types == null) types = receive(CourtTypeRepository.catalog())
        val query = buildMap {
            put("page", page.toString())
            if (keyword.isNotBlank()) put("q", keyword)
            filterSport?.let { put("maMon", it) }
            filterType?.let { put("maLoaiSan", it) }
            filterDay?.let { put("loaiNgay", it) }
            filterStatus?.let { put("trangThai", it) }
            filterDate?.let { put("ngay", it) }
        }
        result = receive(AdminPriceRepository.list(query))
    }

    private fun label(items: List<Pair<String, String>>, code: String) = items.firstOrNull { it.first == code }?.second ?: code

    private fun <T> receive(value: AuthResult<T>): T? = when (value) {
        is AuthResult.Failure -> { error = value.message; null }
        is AuthResult.Success -> value.data.also { if (it == null) error = AuthRepository.invalidResponse().message }
    }

    private fun remote(action: suspend () -> Unit) {
        if (busy || session.current.role != role) return
        busy = true
        error = null
        message = null
        render()
        job = viewLifecycleOwner.lifecycleScope.launch {
            action()
            busy = false
            if (session.current.role == role) render()
        }
    }

    companion object {
        fun forType(id: String) = AdminPricesFragment().apply {
            arguments = Bundle().apply { putString("type", id) }
        }
    }
}
