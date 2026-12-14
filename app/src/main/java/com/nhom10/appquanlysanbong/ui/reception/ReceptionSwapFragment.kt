package com.nhom10.appquanlysanbong.ui.reception

import android.os.Bundle
import android.text.InputFilter
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionShiftSlot
import com.nhom10.appquanlysanbong.data.remote.ReceptionSwapOptions
import com.nhom10.appquanlysanbong.data.remote.ReceptionSwapRequest
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.recordCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class ReceptionSwapFragment : WorkspaceFragment() {
    override val title = "Đề nghị đổi ca"
    override val role = Role.RECEPTION
    private val sourceId get() = requireArguments().getString("shift_id").orEmpty()

    private var options: ReceptionSwapOptions? = null
    private var selected: ReceptionShiftSlot? = null
    private var reason = ""
    private var createdId: String? = null
    private var page = 1
    private var busy = false
    private var error: String? = null
    private var request: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = savedInstanceState ?: return
        reason = saved.getString("reason").orEmpty()
        createdId = saved.getString("created_request_id")
        page = saved.getInt("options_page", 1)
        val target = saved.getStringArray("selected_shift")
        if (target?.size == 6) selected = ReceptionShiftSlot(target[0], target[1], target[2], target[3], target[4], target[5])
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("reason", reason)
        outState.putString("created_request_id", createdId)
        outState.putInt("options_page", page)
        selected?.let {
            outState.putStringArray("selected_shift", arrayOf(it.maPhanCa, it.ngayLamViec, it.tenCa,
                it.gioBatDau, it.gioKetThuc, it.quay))
        }
    }

    override fun onResume() {
        super.onResume()
        if (createdId == null) loadOptions()
    }

    override fun onPause() {
        if (!busy) request?.cancel()
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        if (busy) {
            emptyState("Đang gửi yêu cầu đổi ca…")
            return
        }
        createdId?.let { id ->
            notice("Đã gửi yêu cầu đổi ca $id.", Tone.SUCCESS)
            button("Xem kết quả yêu cầu") { navigator.navigateTo(ReceptionSwapHistoryFragment.forRequest(id)) }
            button("Về lịch làm việc") { parentFragmentManager.popBackStack() }
            return
        }
        button("Lịch sử yêu cầu đổi ca") { navigator.navigateTo(ReceptionSwapHistoryFragment()) }
        error?.let { notice(it, Tone.DANGER) }
        val data = options
        if (data == null) {
            if (error == null) emptyState("Đang tải các ca có thể đổi…")
            else button("Tải lại lựa chọn") { loadOptions() }
            return
        }

        card("Ca của bạn · ${data.caHienTai.tenCa}") { shiftSlot(data.caHienTai) }
        selected?.let { target ->
            card("Ca đề xuất · ${target.tenCa}") { shiftSlot(target) }
            val reasonInput = input("Lý do đổi ca", reason).apply {
                filters = arrayOf(InputFilter.LengthFilter(250))
                doAfterTextChanged { reason = it?.toString().orEmpty() }
            }
            button("Gửi yêu cầu đổi ca", primary = true) {
                val explanation = reason.trim()
                if (explanation.isEmpty()) {
                    reasonInput.error = "Nhập lý do đổi ca."
                    return@button
                }
                send(ReceptionSwapRequest(data.caHienTai.maPhanCa, target.maPhanCa, explanation))
            }
        }
        heading("Ca có thể đề xuất")
        val items = data.options
        if (items.items.isEmpty()) emptyState("Không có ca thỏa điều kiện đổi.")
        items.items.forEach { slot ->
            val active = selected?.maPhanCa == slot.maPhanCa
            recordCard(requireContext(), slot.tenCa, if (active) "Đã chọn" else "Ca có thể đổi", Tone.INFO) {
                shiftSlot(slot)
                if (!active) button("Chọn ca này") {
                    selected = slot
                    render()
                }
            }
        }
        receptionPageNavigation(items.page, items.hasMore) {
            page = it
            loadOptions()
        }
    }

    private fun loadOptions() {
        if (session.current.role != role || busy) return
        request?.cancel()
        error = null
        options = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            when (val result = ReceptionRepository.swapOptions(sourceId, page)) {
                is AuthResult.Failure -> error = result.message
                is AuthResult.Success -> {
                    val data = result.data
                    options = data
                    selected = data?.options?.items?.find { it.maPhanCa == selected?.maPhanCa }
                    if (data == null) error = AuthRepository.invalidResponse().message
                }
            }
            render()
        }
    }

    private fun send(command: ReceptionSwapRequest) {
        if (session.current.role != role || busy || createdId != null || request?.isActive == true) return
        busy = true
        error = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            val result = try {
                ReceptionRepository.requestSwap(command)
            } finally {
                busy = false
            }
            when (result) {
                is AuthResult.Failure -> {
                    error = result.message + " Hãy tải lại lựa chọn hoặc kiểm tra lịch sử yêu cầu."
                    options = null
                    selected = null
                }
                is AuthResult.Success -> {
                    val created = result.data
                    if (created == null) {
                        error = "Chưa xác nhận được kết quả. Hãy kiểm tra lịch sử yêu cầu."
                        options = null
                    } else {
                        createdId = created.maYeuCau
                    }
                }
            }
            render()
        }
    }

    companion object {
        fun forShift(id: String) = ReceptionSwapFragment().apply {
            arguments = Bundle().apply { putString("shift_id", id) }
        }
    }
}
