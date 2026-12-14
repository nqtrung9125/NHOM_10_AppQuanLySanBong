package com.nhom10.appquanlysanbong.ui.management

import android.os.Bundle
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.ManagementStaffRepository
import com.nhom10.appquanlysanbong.data.remote.ManagementSwap
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.shiftSlot
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel

internal class ManagerSwapRequestsFragment : ManagerStaffScreen() {
    override val title = "Yêu cầu đổi ca"
    private val id get() = arguments?.getString("id")
    private val statuses = listOf(null, "CHO_DUYET", "DA_DUYET", "TU_CHOI")
    private var filter = 1
    private var page = 1
    private var list: ReceptionPage<ManagementSwap>? = null
    private var detail: ManagementSwap? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        filter = savedInstanceState?.getInt("filter", 1) ?: 1
        page = savedInstanceState?.getInt("page", 1) ?: 1
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("filter", filter)
        outState.putInt("page", page)
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() = runRequest { fetch() }

    private suspend fun fetch() {
        val request = id
        if (request != null) detail = receive(ManagementStaffRepository.swap(request))
        else list = receive(ManagementStaffRepository.swaps(statuses[filter], page))
    }

    override fun WorkspaceContent.content() {
        if (requestState()) return
        button("Tải lại") { load() }
        if (id != null) {
            detail?.let { detailCard(it) }
            return
        }
        filters(requireContext(), statuses.map { it?.let(::statusLabel) ?: "Tất cả" }, filter) {
            filter = it
            page = 1
            load()
        }
        val data = list ?: return
        if (data.items.isEmpty()) emptyState("Không có yêu cầu đổi ca.")
        data.items.forEach { row ->
            recordCard(requireContext(), row.maYeuCau, statusLabel(row.trangThai), statusTone(row.trangThai)) {
                valueRow("Người gửi", row.nguoiGui ?: "Chưa có dữ liệu", icon = R.drawable.ic_person)
                valueRow("Gửi lúc", row.thoiDiemGui.sqlDateTimeLabel(), icon = R.drawable.ic_status_clock)
                button("Xem yêu cầu", primary = true) { navigator.navigateTo(forRequest(row.maYeuCau)) }
            }
        }
        receptionPageNavigation(data.page, data.hasMore) { page = it; load() }
    }

    private fun WorkspaceContent.detailCard(row: ManagementSwap) {
        recordCard(requireContext(), row.maYeuCau, statusLabel(row.trangThai), statusTone(row.trangThai)) {
            valueRow("Lý do", row.lyDo)
            valueRow("Gửi lúc", row.thoiDiemGui.sqlDateTimeLabel(), icon = R.drawable.ic_status_clock)
            row.nguoiDuyet?.let { valueRow("Người xử lý", it, icon = R.drawable.ic_person) }
        }
        card("Ca hiện tại khi gửi") {
            valueRow("Lễ tân", row.nguoiGui ?: "Chưa có dữ liệu", icon = R.drawable.ic_person)
            heading(row.caHienTai.tenCa)
            shiftSlot(row.caHienTai)
        }
        card("Ca đề xuất khi gửi") {
            valueRow("Lễ tân", row.nhanVienDeXuat ?: "Chưa có dữ liệu", icon = R.drawable.ic_person)
            row.caDeXuat?.let {
                heading(it.tenCa)
                shiftSlot(it)
            } ?: paragraph("Chưa có phân ca đề xuất.")
        }
        if (row.trangThai == "CHO_DUYET") {
            if (row.coTheDuyet) {
                actionRow("Duyệt đổi ca", { decide(row.maYeuCau, true) }, "Từ chối yêu cầu", danger = true) {
                    decide(row.maYeuCau, false)
                }
            } else {
                paragraph("Hai phân ca hiện không đủ điều kiện duyệt.")
                dangerButton("Từ chối yêu cầu") { decide(row.maYeuCau, false) }
            }
        }
    }

    private fun decide(request: String, approve: Boolean) {
        val title = if (approve) "Duyệt đổi ca" else "Từ chối đổi ca"
        val prompt = if (approve) "Hoán đổi nhân viên giữa hai phân ca đã công bố?" else "Từ chối yêu cầu này?"
        confirm(title, prompt) {
            runRequest {
                val success = receive(ManagementStaffRepository.decide(request, approve)) == true
                if (success) {
                    message = if (approve) "Đã duyệt đổi ca." else "Đã từ chối yêu cầu."
                    fetch()
                }
            }
        }
    }

    private fun statusLabel(status: String) = when (status) {
        "CHO_DUYET" -> "Chờ duyệt"
        "DA_DUYET" -> "Đã duyệt"
        "TU_CHOI" -> "Từ chối"
        else -> status
    }

    private fun statusTone(status: String) = when (status) {
        "CHO_DUYET" -> Tone.WARNING
        "DA_DUYET" -> Tone.SUCCESS
        "TU_CHOI" -> Tone.DANGER
        else -> Tone.NEUTRAL
    }

    companion object {
        fun forRequest(id: String) = ManagerSwapRequestsFragment().apply {
            arguments = Bundle().apply { putString("id", id) }
        }
    }
}
