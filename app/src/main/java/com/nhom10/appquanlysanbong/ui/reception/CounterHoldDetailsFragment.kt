package com.nhom10.appquanlysanbong.ui.reception

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionCancelRequest
import com.nhom10.appquanlysanbong.data.remote.ReceptionDepositRequest
import com.nhom10.appquanlysanbong.data.remote.ReceptionHoldStatus
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordAmount
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class CounterHoldDetailsFragment : WorkspaceFragment() {
    override val title = "Giữ sân và tiền cọc"
    override val role = Role.RECEPTION
    private val id get() = requireArguments().getString("booking_code").orEmpty()

    private var status: ReceptionHoldStatus? = null
    private var time: ReceptionTime? = null
    private var countdown: TextView? = null
    private var expiryRequested: Long? = null
    private var request: Job? = null
    private var busy: String? = null
    private var error: String? = null
    private var amountDraft = ""
    private var referenceDraft = ""
    private var reasonDraft = ""

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                reload()
                while (isActive) {
                    delay(1_000)
                    val deadline = status?.takeIf { it.trangThai == "CHO_COC" }?.hanGiuCho
                    val now = time?.now()
                    if (deadline != null && now != null && now >= deadline && busy == null && expiryRequested != deadline) {
                        expiryRequested = deadline
                        reload()
                    } else {
                        updateCountdown()
                    }
                }
            }
        }
    }

    override fun onPause() {
        request?.cancel()
        busy = null
        super.onPause()
    }

    override fun onDestroyView() {
        countdown = null
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        countdown = null
        val loading = busy
        if (loading != null) {
            emptyState(loading)
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        val data = status
        val clock = time
        if (data == null || clock == null) {
            button("Tải trạng thái phiếu") { reload() }
            return
        }

        val context = requireContext()
        val state = BookingStatus.entries.firstOrNull { it.name == data.trangThai }
        recordCard(context, data.maDatSan, state?.label ?: data.trangThai, state?.tone ?: Tone.NEUTRAL) {
            valueRow("Khách hàng", data.hoTen, icon = R.drawable.ic_person)
            valueRow("Sân", data.tenSan, icon = R.drawable.ic_status_court)
            valueRow("Giờ sử dụng", "${clock.dateTime(data.batDauDat)} – ${clock.time(data.ketThucDat)}",
                icon = R.drawable.ic_status_clock)
            valueRow("Hóa đơn", data.maHoaDon)
            valueRow("Tiền thuê đã chốt", data.tienSanDaChot.vnd())
            recordAmount(requireContext(), "Tiền cọc yêu cầu", data.tienCocYeuCau.vnd())
            if (data.trangThai == "CHO_COC") {
                data.hanGiuCho?.let { valueRow("Hạn giữ sân", clock.dateTime(it), icon = R.drawable.ic_status_calendar) }
                val counter = TextView(context).apply {
                    textSize = 14f
                    setTextColor(ContextCompat.getColor(context, Tone.WARNING.textColor))
                }
                countdown = counter
                add(counter)
                updateCountdown()
            }
        }
        data.giaoDichCoc?.let { payment ->
            recordCard(context, "Biên nhận cọc", "Thành công", Tone.SUCCESS) {
                valueRow("Mã giao dịch", payment.maThanhToan)
                recordAmount(requireContext(), "Đã thu", payment.soTien.vnd())
                valueRow("Phương thức", when (payment.phuongThuc) {
                    "TIEN_MAT" -> "Tiền mặt"
                    "NGAN_HANG" -> "Chuyển khoản"
                    "VI_DIEN_TU" -> "Ví điện tử"
                    else -> payment.phuongThuc
                })
                payment.maThamChieu?.let { valueRow("Mã biên nhận", it) }
                payment.thoiDiemHoanTat?.let { valueRow("Hoàn tất", it.sqlDateTimeLabel()) }
            }
        }
        if (data.coTheThuCocTienMat && (data.hanGiuCho ?: 0) > clock.now()) cashForm(data)
        if (data.coTheHuy && (data.trangThai != "CHO_COC" || (data.hanGiuCho ?: 0) > clock.now())) cancelForm(data)
        if (data.trangThai == "DA_HUY" && data.giaoDichCoc != null) {
            notice(if (data.duDieuKienYeuCauHoanCoc) {
                "Phiếu đã hủy đủ điều kiện gửi yêu cầu hoàn cọc. Hoàn tiền cần xử lý theo nghiệp vụ riêng."
            } else "Phiếu đã hủy trong thời hạn dưới 12 giờ trước giờ chơi. Khoản cọc chưa được hoàn qua thao tác này.")
        }
        button("Tải lại trạng thái") { reload() }
        actionRow("Xem chi tiết phiếu", { navigator.navigateTo(ReceptionDetailsFragment.booking(id)) },
            "Xem giao dịch") { navigator.navigateTo(ReceptionDetailsFragment.payments(id)) }
    }

    private fun WorkspaceContent.cashForm(data: ReceptionHoldStatus) {
        card("Thu cọc tiền mặt") {
            val amount = input("Số tiền đã nhận (đồng)", amountDraft, numeric = true)
            val reference = input("Mã biên nhận thực tế", referenceDraft)
            paragraph("Chuyển khoản và ví điện tử chỉ hiện kết quả khi Backend có giao dịch thành công để đối chiếu.")
            button("Xác nhận đã nhận tiền mặt", primary = true) {
                amountDraft = amount.text.toString().trim()
                referenceDraft = reference.text.toString().trim()
                val received = amountDraft.toLongOrNull()
                if (received == null || received != data.tienCocYeuCau) {
                    amount.error = "Nhập đúng số tiền cọc ${data.tienCocYeuCau.vnd()}."
                    return@button
                }
                if (referenceDraft.length !in 1..80 || referenceDraft.any { it !in ' '..'~' }) {
                    reference.error = "Nhập mã biên nhận từ 1 đến 80 ký tự ASCII."
                    return@button
                }
                val deposit = ReceptionDepositRequest(received, "TIEN_MAT", referenceDraft, daNhanTienMat = true)
                confirm("Xác nhận thu cọc", "Bạn đã nhận đủ ${received.vnd()} theo biên nhận $referenceDraft?") {
                    submit("Đang xác nhận và đối chiếu biên nhận…") { ReceptionRepository.deposit(id, deposit) }
                }
            }
        }
    }

    private fun WorkspaceContent.cancelForm(data: ReceptionHoldStatus) {
        card("Hủy giữ sân") {
            val reason = input("Lý do hủy", reasonDraft)
            val paid = data.trangThai == "DA_XAC_NHAN"
            dangerButton(if (paid) "Hủy phiếu đã cọc" else "Hủy giữ sân") {
                reasonDraft = reason.text.toString().trim()
                if (reasonDraft.length !in 1..250) {
                    reason.error = "Nhập lý do từ 1 đến 250 ký tự."
                    return@dangerButton
                }
                val request = ReceptionCancelRequest(reasonDraft, daXacNhanHuyPhieuDaCoc = paid)
                confirm("Xác nhận hủy phiếu",
                    if (paid) "Khoản cọc đã thu được lưu lại. Nếu đủ điều kiện, khoản hoàn cần một yêu cầu riêng."
                    else "Khung giờ sẽ được mở lại cho khách khác.") {
                    submit("Đang hủy phiếu…") { ReceptionRepository.cancel(id, request) }
                }
            }
        }
    }

    private fun updateCountdown() {
        val deadline = status?.hanGiuCho ?: return
        val now = time?.now() ?: return
        val millis = (deadline - now).coerceAtLeast(0L)
        val seconds = (millis + 999) / 1_000
        countdown?.text = if (seconds > 0) "Còn ${seconds / 60} phút ${seconds % 60} giây giữ sân"
            else "Đã đến hạn giữ sân. Đang kiểm tra trạng thái."
    }

    private fun reload() = submit("Đang tải trạng thái phiếu…") { ReceptionRepository.paymentStatus(id) }

    private fun submit(message: String, call: suspend () -> AuthResult<ReceptionHoldStatus>) {
        if (busy != null || session.current.role != role) return
        busy = message
        error = null
        status = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            val response = call()
            busy = null
            when (response) {
                is AuthResult.Failure -> error = response.message
                is AuthResult.Success -> {
                    val data = response.data
                    if (data == null) error = AuthRepository.invalidResponse().message
                    else {
                        status = data
                        time = ReceptionTime(data.clock)
                    }
                }
            }
            render()
        }
    }

    companion object {
        fun forCode(code: String) = CounterHoldDetailsFragment().apply {
            arguments = Bundle().apply { putString("booking_code", code) }
        }
    }
}
