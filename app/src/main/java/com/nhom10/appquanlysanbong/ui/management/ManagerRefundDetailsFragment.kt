package com.nhom10.appquanlysanbong.ui.management

import android.os.Bundle
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ManagementRefundDetail
import com.nhom10.appquanlysanbong.data.remote.ManagementRefundRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ManagerRefundDetailsFragment : WorkspaceFragment() {
    override val title = "Chi tiết hoàn cọc"
    override val role = Role.MANAGER
    private val refundId get() = requireNotNull(requireArguments().getString("refund_id"))
    private var detail: ManagementRefundDetail? = null
    private var loadError: String? = null
    private var actionError: String? = null
    private var loading: Job? = null
    private var submitting = false
    private var partialAmount = ""
    private var paidAmount = ""
    private var receipt = ""

    override fun onResume() {
        super.onResume()
        if (!submitting) load()
    }

    private fun load() {
        if (session.current.role != role) return
        loading?.cancel()
        detail = null
        loadError = null
        render()
        loading = viewLifecycleOwner.lifecycleScope.launch {
            when (val result = ManagementRefundRepository.detail(refundId)) {
                is AuthResult.Success -> {
                    detail = result.data
                    if (result.data == null) loadError = AuthRepository.invalidResponse().message
                }
                is AuthResult.Failure -> loadError = result.message
            }
            render()
        }
    }

    private fun submit(action: suspend () -> AuthResult<ManagementRefundDetail>) {
        if (submitting || session.current.role != role) return
        submitting = true
        actionError = null
        render()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                when (val result = action()) {
                    is AuthResult.Success -> {
                        if (result.data != null) {
                            detail = result.data
                            Toast.makeText(requireContext(), result.message ?: "Đã cập nhật yêu cầu.", Toast.LENGTH_SHORT).show()
                        } else actionError = AuthRepository.invalidResponse().message
                    }
                    is AuthResult.Failure -> actionError = result.message
                }
            } finally {
                submitting = false
            }
            if (actionError != null) load() else render()
        }
    }

    override fun WorkspaceContent.content() {
        actionError?.let { notice(it, Tone.DANGER) }
        val data = detail
        if (data == null) {
            val error = loadError
            if (error == null) emptyState("Đang tải yêu cầu hoàn cọc…")
            else {
                notice(error, Tone.DANGER)
                button("Thử lại") { load() }
            }
            return
        }
        val row = data.yeuCau
        val status = RefundStatus.entries.firstOrNull { it.name == row.trangThai }
        card(row.maThanhToan) {
            badge(status?.label ?: row.trangThai, status?.tone ?: Tone.NEUTRAL)
            refundSummary(row)
            valueRow("Giao dịch cọc gốc", data.maThanhToanGoc)
            valueRow("Lý do đề nghị", data.lyDo)
            data.thoiDiemHoanTat?.let { valueRow("Hoàn tất lúc", it.sqlDateTimeLabel()) }
            data.maThamChieu?.let { valueRow("Mã tham chiếu", it) }
        }
        if (status == RefundStatus.CHO_XU_LY || status == RefundStatus.DA_DUYET) {
            card("Đối chiếu khoản hoàn") {
                valueRow("Hủy đúng hạn và có cọc thực thu", if (data.duDieuKien) "Có" else "Không đạt")
                valueRow("Số tiền có thể hoàn cho yêu cầu", data.soTienCoTheHoan.vnd())
                if (data.coThongTinNhanTien) {
                    valueRow("Ngân hàng", data.tenNganHang)
                    valueRow("Số tài khoản", data.soTaiKhoan)
                    valueRow("Chủ tài khoản", data.tenChuTaiKhoan)
                } else notice("Thiếu thông tin tài khoản nhận tiền hợp lệ.", Tone.DANGER)
            }
        }
        if (submitting) {
            paragraph("Đang gửi yêu cầu xử lý…")
            return
        }
        when (status) {
            RefundStatus.CHO_XU_LY -> decision(data)
            RefundStatus.DA_DUYET -> confirmation(data)
            else -> Unit
        }
    }

    private fun WorkspaceContent.decision(data: ManagementRefundDetail) {
        val requested = data.yeuCau.soTienDeNghi ?: 0L
        val maximum = minOf(requested, data.soTienCoTheHoan)
        if (data.duDieuKien && data.coThongTinNhanTien && maximum > 0) {
            if (maximum == requested) button("Duyệt toàn bộ · ${requested.vnd()}", primary = true) {
                approve(requested)
            }
            if (requested > 1) {
                val amount = input("Số tiền duyệt một phần (đ)", partialAmount, numeric = true)
                button("Duyệt một phần") {
                    partialAmount = amount.text.toString().trim()
                    val value = partialAmount.toLongOrNull()
                    if (value == null || value <= 0 || value > maximum || value >= requested) {
                        amount.error = "Nhập số dương, nhỏ hơn đề nghị và tối đa ${maximum.vnd()}."
                    } else approve(value)
                }
            }
        }
        dangerButton("Từ chối yêu cầu") {
            confirm("Từ chối hoàn cọc", "Khách hàng sẽ nhận thông báo kết quả.") {
                submit { ManagementRefundRepository.reject(refundId) }
            }
        }
    }

    private fun approve(amount: Long) {
        confirm("Duyệt hoàn cọc", "Duyệt ${amount.vnd()}. Khoản này sẽ chuyển sang chờ chuyển tiền.") {
            submit { ManagementRefundRepository.approve(refundId, amount) }
        }
    }

    private fun WorkspaceContent.confirmation(data: ManagementRefundDetail) {
        val approved = data.yeuCau.soTienDuyet ?: return
        if (!data.duDieuKien || !data.coThongTinNhanTien || approved <= 0 || approved > data.soTienCoTheHoan) return
        notice("Đối chiếu ngân hàng và chỉ xác nhận sau khi khoản tiền đã được chuyển thực tế.")
        val amount = input("Số tiền đã chuyển (đ)", paidAmount, numeric = true)
        val reference = input("Mã tham chiếu giao dịch ngân hàng", receipt)
        button("Xác nhận đã hoàn tiền", primary = true) {
            paidAmount = amount.text.toString().trim()
            receipt = reference.text.toString().trim()
            when {
                paidAmount.toLongOrNull() != approved -> amount.error = "Số tiền phải bằng ${approved.vnd()}."
                receipt.length !in 1..80 || receipt.any { it !in ' '..'~' } ->
                    reference.error = "Nhập mã tham chiếu thực tế từ 1 đến 80 ký tự ASCII."
                else -> confirm("Xác nhận giao dịch ngân hàng", "Đã chuyển ${approved.vnd()} với mã $receipt?") {
                    submit { ManagementRefundRepository.confirm(refundId, approved, receipt) }
                }
            }
        }
    }

    companion object {
        fun forRefund(id: String) = ManagerRefundDetailsFragment().apply {
            arguments = Bundle().apply { putString("refund_id", id) }
        }
    }
}
