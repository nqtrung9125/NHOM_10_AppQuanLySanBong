package com.nhom10.appquanlysanbong.ui.notifications

import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.NotificationItem
import com.nhom10.appquanlysanbong.data.remote.NotificationRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.management.ManagerRefundDetailsFragment
import com.nhom10.appquanlysanbong.ui.management.ManagerSwapRequestsFragment
import com.nhom10.appquanlysanbong.ui.reception.ReceptionMatchmakingFragment
import com.nhom10.appquanlysanbong.ui.reception.ReceptionShiftsFragment
import com.nhom10.appquanlysanbong.ui.reception.ReceptionSwapHistoryFragment
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class NotificationsFragment : WorkspaceFragment() {
    override val title = "Thông báo"
    override val role get() = when {
        arguments?.getBoolean("admin") == true -> Role.ADMIN
        arguments?.getBoolean("manager") == true -> Role.MANAGER
        arguments?.getBoolean("reception") == true -> Role.RECEPTION
        else -> Role.CUSTOMER
    }

    private var unreadOnly = false
    private var page = 1
    private var count: Int? = null
    private var data: ReceptionPage<NotificationItem>? = null
    private var error: String? = null
    private var job: Job? = null
    private var loading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        unreadOnly = savedInstanceState?.getBoolean("unread") ?: false
        page = savedInstanceState?.getInt("page", 1) ?: 1
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("unread", unreadOnly)
        outState.putInt("page", page)
    }

    override fun onResume() {
        super.onResume()
        launchRequest { refresh() }
    }

    override fun onPause() {
        job?.cancel()
        loading = false
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        if (loading) {
            emptyState("Đang tải thông báo…")
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        count?.let {
            valueRow("Chưa đọc", it.toString(), emphasized = true)
            if (it > 0) button("Đánh dấu tất cả đã đọc") {
                launchRequest {
                    if (receive(NotificationRepository.readAll()) == true) {
                        page = 1
                        refresh()
                    }
                }
            }
        }
        button("Tải lại") { launchRequest { refresh() } }
        filters(requireContext(), listOf("Tất cả", "Chưa đọc"), if (unreadOnly) 1 else 0) {
            val next = it == 1
            if (next != unreadOnly) {
                unreadOnly = next
                page = 1
                launchRequest { refresh() }
            }
        }
        val notices = data ?: return
        if (notices.items.isEmpty()) emptyState(if (unreadOnly) "Không có thông báo chưa đọc." else "Chưa có thông báo.")
        notices.items.forEach { item -> showNotice(item) }
        receptionPageNavigation(notices.page, notices.hasMore) { page = it; launchRequest { refresh() } }
    }

    private fun WorkspaceContent.showNotice(item: NotificationItem) {
        val unread = item.thoiDiemDoc == null
        val type = when (item.loaiSuKien) {
            "THOI_TIET" -> "Cảnh báo thời tiết"
            "DAT_COC_THANH_CONG" -> "Thanh toán cọc thành công"
            "DAT_SAN" -> "Giữ sân thành công"
            "SAP_HET_GIO" -> "Sắp hết giờ thuê sân"
            "HOAN_COC_THANH_CONG" -> "Hoàn cọc thành công"
            "HOAN_COC_DA_DUYET" -> "Đã duyệt hoàn cọc"
            "HOAN_COC_TU_CHOI" -> "Yêu cầu hoàn cọc bị từ chối"
            "HUY_DAT_SAN" -> "Booking đã hủy"
            "DOI_LICH" -> "Dời lịch thành công"
            "PASS_SAN_THANH_CONG" -> "Pass sân thành công"
            "NHAC_CHIA_TIEN" -> "Nhắc chia tiền nhóm"
            "YEU_CAU_HOAN_COC" -> "Yêu cầu hoàn cọc mới"
            "YEU_CAU_DOI_CA" -> "Yêu cầu đổi ca mới"
            "DOI_CA_KET_QUA" -> "Kết quả đổi ca"
            "LICH_DOI_CA" -> "Lịch làm việc"
            "CAP_KEO_CHOT", "CAP_KEO_TU_CHOI", "CAP_KEO_HET_GIO" -> "Cáp kèo"
            else -> "Thông báo"
        }
        val statusLabel = if (unread) "● Chưa đọc" else "Đã đọc"
        val tone = when {
            unread && item.loaiSuKien == "THOI_TIET" -> Tone.WARNING
            unread -> Tone.INFO
            else -> Tone.NEUTRAL
        }
        recordCard(requireContext(), type, statusLabel, tone) {
            paragraph(item.noiDung)
            valueRow("Gửi lúc", item.thoiDiemGui.sqlDateTimeLabel())
            item.thoiDiemDoc?.let { valueRow("Đã đọc lúc", it.sqlDateTimeLabel()) }
            val target = target(item)
            if (target != null) button("Mở nội dung liên quan") {
                if (!unread) navigator.navigateTo(target)
                else launchRequest {
                    if (receive(NotificationRepository.read(item.maThongBao)) == true) navigator.navigateTo(target)
                }
            }
            if (unread) button("Đánh dấu đã đọc") {
                launchRequest { if (receive(NotificationRepository.read(item.maThongBao)) == true) refresh() }
            }
        }
    }

    private fun target(item: NotificationItem): Fragment? {
        val id = item.maDoiTuong?.takeIf { it.length in 1..20 && it.isNotBlank() }
        if (role == Role.CUSTOMER) {
            return when {
                id != null && item.loaiSuKien in setOf("DAT_SAN", "DAT_COC_THANH_CONG", "DOI_LICH", "PASS_SAN_THANH_CONG") ->
                    com.nhom10.appquanlysanbong.ui.booking.BookingDetailFragment.forBooking(id)
                item.loaiSuKien == "THOI_TIET" ->
                    com.nhom10.appquanlysanbong.ui.weather.WeatherFragment()
                item.loaiSuKien == "NHAC_CHIA_TIEN" ->
                    com.nhom10.appquanlysanbong.ui.match.SplitBillFragment()
                else -> null
            }
        }
        if (id == null) return null
        if (role == Role.MANAGER) return when (item.loaiSuKien) {
            "YEU_CAU_HOAN_COC" -> ManagerRefundDetailsFragment.forRefund(id)
            "YEU_CAU_DOI_CA" -> ManagerSwapRequestsFragment.forRequest(id)
            else -> null
        }
        if (role != Role.RECEPTION) return null
        return when (item.loaiSuKien) {
            "DOI_CA_KET_QUA" -> ReceptionSwapHistoryFragment.forRequest(id)
            "LICH_DOI_CA" -> ReceptionShiftsFragment()
            "CAP_KEO_CHOT", "CAP_KEO_TU_CHOI", "CAP_KEO_HET_GIO" -> ReceptionMatchmakingFragment.forProposal(id)
            else -> null
        }
    }

    private suspend fun refresh() {
        data = null
        count = null
        val first = receive(NotificationRepository.list(unreadOnly, page))
        data = if (first != null && page > 1 && first.items.isEmpty()) {
            page = 1
            receive(NotificationRepository.list(unreadOnly, page))
        } else first
        val listError = error
        count = receive(NotificationRepository.unreadCount())
        if (listError != null) error = listError
    }

    private fun <T> receive(result: AuthResult<T>): T? = when (result) {
        is AuthResult.Failure -> { error = result.message; null }
        is AuthResult.Success -> result.data.also { if (it == null) error = AuthRepository.invalidResponse().message }
    }

    private fun launchRequest(block: suspend () -> Unit) {
        if (loading || session.current.role != role) return
        loading = true
        error = null
        render()
        job = viewLifecycleOwner.lifecycleScope.launch {
            block()
            loading = false
            render()
        }
    }

    companion object {
        fun forAdmin() = NotificationsFragment().apply {
            arguments = Bundle().apply { putBoolean("admin", true) }
        }

        fun forManager() = NotificationsFragment().apply {
            arguments = Bundle().apply { putBoolean("manager", true) }
        }

        fun forReception() = NotificationsFragment().apply {
            arguments = Bundle().apply { putBoolean("reception", true) }
        }
    }
}
