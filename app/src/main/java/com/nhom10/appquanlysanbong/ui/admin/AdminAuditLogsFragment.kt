package com.nhom10.appquanlysanbong.ui.admin

import android.app.DatePickerDialog
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.InputFilter
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AdminAuditDetail
import com.nhom10.appquanlysanbong.data.remote.AdminAuditEntry
import com.nhom10.appquanlysanbong.data.remote.AdminAuditFilters
import com.nhom10.appquanlysanbong.data.remote.AdminAuditRepository
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.sqlDateLabel
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class AdminAuditLogsFragment : WorkspaceFragment() {
    override val role = Role.ADMIN
    override val title get() = if (logId == null) "Nhật ký hệ thống" else "Chi tiết nhật ký"
    private val logId get() = arguments?.getString("log_id")
    private var keyword = ""
    private var accountId = ""
    private var currentRole: String? = null
    private var action: String? = null
    private var objectType: String? = null
    private var fromDate: String? = null
    private var toDate: String? = null
    private var page = 1
    private var rows: ReceptionPage<AdminAuditEntry>? = null
    private var detail: AdminAuditDetail? = null
    private var options: AdminAuditFilters? = null
    private var optionsError: String? = null
    private var error: String? = null
    private var busy = true
    private var request: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keyword = savedInstanceState?.getString("keyword").orEmpty()
        accountId = savedInstanceState?.getString("account_id").orEmpty()
        currentRole = savedInstanceState?.getString("current_role")
        action = savedInstanceState?.getString("action")
        objectType = savedInstanceState?.getString("object_type")
        fromDate = savedInstanceState?.getString("from_date")
        toDate = savedInstanceState?.getString("to_date")
        page = savedInstanceState?.getInt("page")?.coerceAtLeast(1) ?: 1
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("keyword", keyword)
        outState.putString("account_id", accountId)
        outState.putString("current_role", currentRole)
        outState.putString("action", action)
        outState.putString("object_type", objectType)
        outState.putString("from_date", fromDate)
        outState.putString("to_date", toDate)
        outState.putInt("page", page)
    }

    override fun onResume() {
        super.onResume()
        load(refreshOptions = options == null)
    }

    override fun onPause() {
        request?.cancel()
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        if (busy) {
            emptyState("Đang tải nhật ký…")
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        if (logId != null) {
            detail?.let { showDetail(it) }
            button("Tải lại") { load() }
        } else {
            filterForm()
            rows?.let { showRows(it) }
        }
    }

    private fun WorkspaceContent.filterForm() {
        val search = input("Từ khóa nhật ký", keyword).apply {
            filters = arrayOf(InputFilter.LengthFilter(100))
        }
        val account = input("Mã tài khoản thực hiện", accountId).apply {
            filters = arrayOf(InputFilter.LengthFilter(20))
        }
        val roles = listOf(null) + Role.entries.mapNotNull { it.databaseValue }
        val rolePicker = choice("Vai trò hiện tại", roles.map { it?.accountRoleLabel() ?: "Tất cả" },
            roles.indexOf(currentRole).coerceAtLeast(0))

        optionsError?.let { notice(it) }
        val actions = listOf(null) + (options?.actions.orEmpty() + listOfNotNull(action)).distinct()
        val actionPicker = choice("Hành động", actions.map { it?.let(::actionLabel) ?: "Tất cả" },
            actions.indexOf(action).coerceAtLeast(0))
        val types = listOf(null) + (options?.objectTypes.orEmpty() + listOfNotNull(objectType)).distinct()
        val typePicker = choice("Loại đối tượng", types.map { it ?: "Tất cả" },
            types.indexOf(objectType).coerceAtLeast(0))

        fun readForm() {
            keyword = search.text.toString().trim()
            accountId = account.text.toString().trim()
            currentRole = roles.getOrNull(rolePicker.selectedItemPosition)
            action = actions.getOrNull(actionPicker.selectedItemPosition)
            objectType = types.getOrNull(typePicker.selectedItemPosition)
            page = 1
        }

        button(fromDate?.let { "Từ ngày · ${it.sqlDateLabel()}" } ?: "Chọn từ ngày") {
            pickDate(fromDate) {
                readForm()
                fromDate = it
                load()
            }
        }
        button(toDate?.let { "Đến ngày · ${it.sqlDateLabel()}" } ?: "Chọn đến ngày") {
            pickDate(toDate) {
                readForm()
                toDate = it
                load()
            }
        }
        button("Tìm và lọc", primary = true) { readForm(); load() }
        button("Xóa bộ lọc") {
            keyword = ""
            accountId = ""
            currentRole = null
            action = null
            objectType = null
            fromDate = null
            toDate = null
            page = 1
            load()
        }
        button("Tải lại") { readForm(); load(refreshOptions = true) }
    }

    private fun WorkspaceContent.showRows(data: ReceptionPage<AdminAuditEntry>) {
        if (data.items.isEmpty()) emptyState("Chưa tìm thấy nhật ký phù hợp.")
        data.items.forEach { item ->
            card(item.nguoiThucHien) {
                actionHeading(item.hanhDong)
                valueRow("Mã nhật ký", item.maNhatKy)
                valueRow("Mã tài khoản", item.maTaiKhoan)
                valueRow("Đối tượng", item.doiTuong)
                valueRow("Thời điểm", item.thoiDiem.sqlDateTimeLabel())
                paragraph(item.noiDung.take(180) + if (item.noiDung.length > 180) "…" else "")
                button("Xem chi tiết") {
                    navigator.navigateTo(forEntry(item.maNhatKy))
                }
            }
        }
        receptionPageNavigation(data.page, data.hasMore) {
            page = it
            load()
            scrollToTop()
        }
    }

    private fun WorkspaceContent.showDetail(data: AdminAuditDetail) {
        val item = data.log
        card(item.maNhatKy) {
            actionHeading(item.hanhDong)
            valueRow("Người thực hiện", item.nguoiThucHien)
            valueRow("Mã tài khoản", item.maTaiKhoan)
            valueRow("Tên đăng nhập", item.tenDangNhap)
            valueRow("Vai trò hiện tại", item.vaiTroHienTai.accountRoleLabel())
            valueRow("Thời điểm", item.thoiDiem.sqlDateTimeLabel())
            valueRow("Đối tượng", item.doiTuong)
            item.loaiDoiTuong?.let { valueRow("Loại đối tượng", it) }
        }
        card("Nội dung nhật ký") { paragraph(item.noiDung) }
        data.target?.let { target ->
            when (target.type) {
                "TAI_KHOAN" -> button("Mở tài khoản") {
                    navigator.navigateTo(AdminAccountDetailsFragment.forAccount(target.id))
                }
                "NHAN_VIEN" -> button("Mở hồ sơ phân quyền") {
                    navigator.navigateTo(AdminEmployeesFragment.forEmployee(target.id))
                }
                "SAN" -> button("Mở thông tin sân") {
                    navigator.navigateTo(EditCourtFragment.forId(target.id))
                }
            }
        }
    }

    private fun WorkspaceContent.actionHeading(code: String) {
        val icon = when (code) {
            "DOI_TT_TAI_KHOAN" -> R.drawable.ic_lock
            "PHAN_VAI_TRO", "CONG_BO_LICH" -> R.drawable.ic_people
            "DOI_TRANG_THAI", "THEM_SAN", "SUA_SAN" -> R.drawable.ic_ball
            else -> R.drawable.ic_history
        }
        add(TextView(requireContext()).apply {
            text = actionLabel(code)
            textSize = 15f
            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
            compoundDrawableTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.brand))
            compoundDrawablePadding = resources.getDimensionPixelSize(R.dimen.space_s)
        }, gap = 8)
    }

    private fun actionLabel(code: String): String {
        val label = adminAuditActionName(code)
        return if (label == code) code else "$label · $code"
    }

    private fun pickDate(value: String?, selected: (String) -> Unit) {
        val date = value?.let { LocalDate.parse(it) } ?: LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
        DatePickerDialog(requireContext(), { _, year, month, day ->
            selected(LocalDate.of(year, month + 1, day).toString())
        }, date.year, date.monthValue - 1, date.dayOfMonth).show()
    }

    private fun load(refreshOptions: Boolean = false) {
        if (session.current.role != role) return
        request?.cancel()
        rows = null
        detail = null
        error = null
        val firstDay = fromDate
        val lastDay = toDate
        if (firstDay != null && lastDay != null && firstDay > lastDay) {
            busy = false
            error = "Từ ngày phải trước hoặc bằng đến ngày."
            render()
            return
        }
        busy = true
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            val id = logId
            if (id == null) {
                val query = buildMap {
                    put("page", page.toString())
                    if (keyword.isNotBlank()) put("keyword", keyword)
                    if (accountId.isNotBlank()) put("accountId", accountId)
                    currentRole?.let { put("role", it) }
                    action?.let { put("action", it) }
                    objectType?.let { put("objectType", it) }
                    firstDay?.let { put("fromDate", it) }
                    lastDay?.let { put("toDate", it) }
                }
                rows = read(AdminAuditRepository.list(query)) { error = it }
                if (refreshOptions) {
                    optionsError = null
                    options = read(AdminAuditRepository.filters()) { optionsError = "Bộ lọc nhật ký · $it" }
                }
            } else {
                detail = read(AdminAuditRepository.detail(id)) { error = it }
            }
            busy = false
            render()
        }
    }

    private fun <T> read(result: AuthResult<T>, onError: (String) -> Unit): T? = when (result) {
        is AuthResult.Success -> result.data.also {
            if (it == null) onError(AuthRepository.invalidResponse().message)
        }
        is AuthResult.Failure -> null.also { onError(result.message) }
    }

    companion object {
        fun forEntry(id: String) = AdminAuditLogsFragment().apply {
            arguments = Bundle().apply { putString("log_id", id) }
        }
    }
}

internal fun adminAuditActionName(code: String): String = when (code) {
    "DOI_TT_TAI_KHOAN" -> "Đổi trạng thái tài khoản"
    "PHAN_VAI_TRO" -> "Phân quyền nhân viên"
    "DOI_TRANG_THAI" -> "Đổi trạng thái sân"
    "CONG_BO_LICH" -> "Công bố lịch"
    "DUYET_HOAN_COC" -> "Duyệt hoàn cọc"
    "XAC_NHAN_HOAN_COC" -> "Xác nhận hoàn cọc"
    "DANG_PASS_SAN" -> "Đăng tin pass sân"
    "RUT_TIN_PASS_SAN" -> "Rút tin pass sân"
    "NHAN_PASS_SAN" -> "Nhận pass sân"
    "CHUYEN_HOA_DON" -> "Chuyển dữ liệu hóa đơn"
    "CHUYEN_HOAN_COC" -> "Chuyển dữ liệu hoàn cọc"
    "THEM_MON_THE_THAO" -> "Thêm môn thể thao"
    "DOI_TEN_MON_THE_THAO" -> "Đổi tên môn thể thao"
    "THEM_LOAI_SAN" -> "Thêm loại sân"
    "SUA_LOAI_SAN" -> "Sửa loại sân"
    "THEM_SAN" -> "Thêm sân"
    "SUA_SAN" -> "Sửa sân"
    "THEM_KHUNG_GIA" -> "Thêm khung giá"
    "SUA_KHUNG_GIA" -> "Sửa khung giá"
    "KET_THUC_KHUNG_GIA" -> "Kết thúc khung giá"
    "THAY_KHUNG_GIA" -> "Thay khung giá"
    else -> code
}
