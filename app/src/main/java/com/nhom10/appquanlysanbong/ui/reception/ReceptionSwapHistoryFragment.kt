package com.nhom10.appquanlysanbong.ui.reception

import android.os.Bundle
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionSwapDetail
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal class ReceptionSwapHistoryFragment : WorkspaceFragment() {
    private val id get() = arguments?.getString("request_id")
    override val title get() = if (id == null) "Lịch sử đổi ca" else "Chi tiết yêu cầu đổi ca"
    override val role = Role.RECEPTION

    private var page = 1
    private var request: Job? = null
    private var body: (WorkspaceContent.() -> Unit)? = null
    private var failure: String? = null
    private var pendingDetail = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = savedInstanceState?.getInt("history_page", 1) ?: 1
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("history_page", page)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (id == null) return
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (isActive) {
                    delay(60_000)
                    if (pendingDetail && request?.isActive != true) load(showLoading = false)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onPause() {
        request?.cancel()
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        val message = failure
        val data = body
        when {
            message != null -> {
                notice(message, Tone.DANGER)
                button("Thử lại") { load() }
            }
            data == null -> emptyState("Đang tải yêu cầu đổi ca…")
            else -> {
                button("Tải lại kết quả") { load() }
                data()
            }
        }
    }

    private fun load(showLoading: Boolean = true) {
        if (session.current.role != role) return
        request?.cancel()
        if (showLoading) body = null
        failure = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            val target = id
            if (target == null) receive(ReceptionRepository.mySwaps(page)) { list ->
                if (list.items.isEmpty()) emptyState("Chưa có yêu cầu đổi ca.")
                list.items.forEach { requestCard(it, showDetails = false) }
                receptionPageNavigation(list.page, list.hasMore) {
                    page = it
                    load()
                }
            } else {
                val result = ReceptionRepository.swapDetail(target)
                (result as? AuthResult.Success<ReceptionSwapDetail>)?.data?.let {
                    pendingDetail = it.trangThai == "CHO_DUYET"
                }
                receive(result) { requestCard(it, showDetails = true) }
            }
        }
    }

    private fun <T> receive(result: AuthResult<T>, show: WorkspaceContent.(T) -> Unit) {
        when (result) {
            is AuthResult.Failure -> failure = result.message
            is AuthResult.Success -> {
                val data = result.data
                if (data == null) failure = AuthRepository.invalidResponse().message
                else body = { show(data) }
            }
        }
        render()
    }

    private fun WorkspaceContent.requestCard(data: ReceptionSwapDetail, showDetails: Boolean) {
        val (status, tone) = when (data.trangThai) {
            "CHO_DUYET" -> "Chờ duyệt" to Tone.WARNING
            "DA_DUYET" -> "Đã duyệt" to Tone.SUCCESS
            "TU_CHOI" -> "Từ chối" to Tone.DANGER
            else -> data.trangThai to Tone.NEUTRAL
        }
        recordCard(requireContext(), data.maYeuCau, status, tone) {
            valueRow("Gửi lúc", data.thoiDiemGui.sqlDateTimeLabel())
            valueRow("Lý do", data.lyDo)
            data.tenNguoiDuyet?.let { valueRow("Người duyệt", it) }
            if (showDetails) {
                heading("Ca hiện tại · ${data.caHienTai.tenCa}", size = 14f)
                shiftSlot(data.caHienTai)
                heading("Ca đề xuất · ${data.caDeXuat.tenCa}", size = 14f)
                shiftSlot(data.caDeXuat)
                if (data.trangThai == "DA_DUYET") button("Xem lịch đã cập nhật") {
                    navigator.navigateTo(ReceptionShiftsFragment.forWeek(data.caDeXuat.ngayLamViec))
                }
            } else {
                valueRow("Ca hiện tại", "${data.caHienTai.tenCa} · ${data.caHienTai.ngayLamViec.sqlDateLabel()}")
                valueRow("Ca đề xuất", "${data.caDeXuat.tenCa} · ${data.caDeXuat.ngayLamViec.sqlDateLabel()}")
                button("Xem chi tiết yêu cầu") { navigator.navigateTo(forRequest(data.maYeuCau)) }
            }
        }
    }

    companion object {
        fun forRequest(id: String) = ReceptionSwapHistoryFragment().apply {
            arguments = Bundle().apply { putString("request_id", id) }
        }
    }
}
