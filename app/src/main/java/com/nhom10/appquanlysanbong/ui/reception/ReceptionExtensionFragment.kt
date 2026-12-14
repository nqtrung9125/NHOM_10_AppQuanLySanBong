package com.nhom10.appquanlysanbong.ui.reception

import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionExtensionOptions
import com.nhom10.appquanlysanbong.data.remote.ReceptionExtensionPreview
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

internal class ReceptionExtensionFragment : WorkspaceFragment() {
    override val title = "Gia hạn sân"
    override val role = Role.RECEPTION
    private val id get() = requireArguments().getString("booking_id").orEmpty()

    private var options: ReceptionExtensionOptions? = null
    private var selectedEnd: String? = null
    private var preview: ReceptionExtensionPreview? = null
    private var error: String? = null
    private var busy: String? = null
    private var request: Job? = null
    private var applying = false
    private var applied = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedEnd = savedInstanceState?.getString("extension_end")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("extension_end", selectedEnd)
    }

    override fun onResume() {
        super.onResume()
        if (applied) finishExtension()
        else if (!applying) loadOptions()
    }

    override fun onPause() {
        if (!applying) {
            request?.cancel()
            busy = null
        }
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        busy?.let {
            emptyState(it)
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        val data = options
        if (data == null) {
            button("Tải lịch gia hạn") { loadOptions() }
            return
        }

        heading(data.tenSan)
        valueRow("Mã phiếu", data.maDatSan)
        valueRow("Giờ kết thúc hiện tại", data.ketThucCu.sqlDateTimeLabel())
        valueRow("Tiền sân đã chốt", data.tienSanHienTai.vnd())
        if (data.gioKetThucGoiY.isEmpty()) {
            emptyState(data.lyDoThieuGoiY ?: "Chưa có mốc gia hạn gợi ý trong lịch hiện tại.")
        } else {
            button("Chọn giờ gia hạn gợi ý") {
                AlertDialog.Builder(requireContext()).setTitle("Giờ kết thúc mới")
                    .setItems(data.gioKetThucGoiY.map { it.sqlDateTimeLabel() }.toTypedArray()) { _, index ->
                        chooseEnd(data.gioKetThucGoiY[index])
                    }.show()
            }
        }
        button("Chọn giờ khác trong cùng ngày") { pickTime(data.ketThucCu) }
        button("Tải lại lịch gia hạn") { loadOptions() }

        selectedEnd?.let { end ->
            valueRow("Giờ kết thúc mới", end.sqlDateTimeLabel())
            if (preview == null) button("Kiểm tra và báo giá", primary = true) { loadPreview(end) }
        }
        preview?.let { quote ->
            card("Báo giá gia hạn") {
                valueRow("Giờ kết thúc cũ", quote.ketThucCu.sqlDateTimeLabel())
                valueRow("Giờ kết thúc mới", quote.ketThucMoi.sqlDateTimeLabel())
                valueRow("Tiền sân trước gia hạn", quote.tienSanHienTai.vnd())
                valueRow("Tiền gia hạn", quote.tienGiaHan.vnd())
                valueRow("Tổng tiền sân mới", quote.tienSanSauGiaHan.vnd(), emphasized = true)
                button("Xác nhận gia hạn", primary = true) {
                    confirm("Xác nhận gia hạn", "Gia hạn đến ${quote.ketThucMoi.sqlDateTimeLabel()} với phí ${quote.tienGiaHan.vnd()}?") {
                        applyExtension(quote)
                    }
                }
            }
        }
    }

    private fun pickTime(oldEnd: String) {
        val shown = (selectedEnd ?: oldEnd).substringAfter('T')
        TimePickerDialog(requireContext(), { _, hour, minute ->
            val localTime = String.format(Locale.ROOT, "%02d:%02d:00", hour, minute)
            chooseEnd("${oldEnd.substringBefore('T')}T$localTime")
        }, shown.take(2).toInt(), shown.substring(3, 5).toInt(), true).show()
    }

    private fun chooseEnd(end: String) {
        selectedEnd = end
        loadPreview(end)
    }

    private fun loadOptions() {
        if (busy != null) return
        options = null
        preview = null
        submit("Đang kiểm tra lịch gia hạn…", { ReceptionRepository.extensionOptions(id) }) { data ->
            options = data
            selectedEnd = selectedEnd?.takeIf {
                it.substringBefore('T') == data.ketThucCu.substringBefore('T') && it > data.ketThucCu
            }
        }
    }

    private fun loadPreview(end: String) {
        if (busy != null) return
        preview = null
        submit("Đang kiểm tra và báo giá gia hạn…", { ReceptionRepository.extensionPreview(id, end) }) {
            preview = it
        }
    }

    private fun applyExtension(quote: ReceptionExtensionPreview) {
        if (busy != null || session.current.role != role) return
        preview = null
        options = null
        submit("Đang xác nhận gia hạn…", { ReceptionRepository.extend(id, quote) }, write = true) {
            applied = true
            busy = "Đã gia hạn sân."
            finishExtension()
        }
    }

    private fun finishExtension() {
        if (!isResumed || parentFragmentManager.isStateSaved) return
        Toast.makeText(requireContext(), "Đã gia hạn sân.", Toast.LENGTH_SHORT).show()
        parentFragmentManager.popBackStack()
    }

    private fun <T> submit(message: String, call: suspend () -> AuthResult<T>, write: Boolean = false, success: (T) -> Unit) {
        if (busy != null || session.current.role != role) return
        busy = message
        applying = write
        error = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            val result = try {
                call()
            } finally {
                busy = null
                applying = false
            }
            when (result) {
                is AuthResult.Failure -> error = result.message
                is AuthResult.Success -> {
                    val data = result.data
                    if (data == null) error = AuthRepository.invalidResponse().message else success(data)
                }
            }
            render()
        }
    }

    companion object {
        fun forBooking(id: String) = ReceptionExtensionFragment().apply {
            arguments = Bundle().apply { putString("booking_id", id) }
        }
    }
}
