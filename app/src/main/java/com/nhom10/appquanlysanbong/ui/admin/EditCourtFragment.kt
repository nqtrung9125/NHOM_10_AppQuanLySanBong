package com.nhom10.appquanlysanbong.ui.admin

import android.os.Bundle
import android.text.InputFilter
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AdminCourt
import com.nhom10.appquanlysanbong.data.remote.AdminCourtRepository
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CourtTypeItem
import com.nhom10.appquanlysanbong.data.remote.CourtTypeRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.remote.SaveCourt
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.reception.CourtOperationsFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class EditCourtFragment : WorkspaceFragment() {
    override val role = Role.ADMIN
    override val title get() = if (id == null) "Thêm sân" else "Chi tiết sân"

    private var createdId: String? = null
    private val id get() = createdId ?: arguments?.getString("id")
    private var court: AdminCourt? = null
    private var types: List<CourtTypeItem>? = null
    private var sports: List<ReceptionSport>? = null
    private var sport: String? = null
    private var type: String? = null
    private var name = ""
    private var address = ""
    private var description = ""
    private var initialized = false
    private var busy = false
    private var saved = false
    private var error: String? = null
    private var request: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createdId = savedInstanceState?.getString("created")
        sport = savedInstanceState?.getString("sport")
        type = savedInstanceState?.getString("type")
        name = savedInstanceState?.getString("name").orEmpty()
        address = savedInstanceState?.getString("address").orEmpty()
        description = savedInstanceState?.getString("description").orEmpty()
        initialized = savedInstanceState?.getBoolean("initialized") == true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("created", createdId)
        outState.putString("sport", sport)
        outState.putString("type", type)
        outState.putString("name", name)
        outState.putString("address", address)
        outState.putString("description", description)
        outState.putBoolean("initialized", initialized)
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onPause() {
        request?.cancel()
        busy = false
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        if (busy) {
            emptyState("Đang xử lý thông tin sân…")
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        if (saved) notice("Đã lưu sân.", Tone.SUCCESS)
        button("Tải lại") { load() }

        val current = court
        if (id != null && current == null) return
        val options = types ?: return
        val sportOptions = sports ?: return
        val selectedType = options.firstOrNull { it.maLoaiSan == type && it.maMon == sport }
        val sportLabel = sportOptions.firstOrNull { it.maMon == sport }?.tenMon
        valueRow("Mã sân", current?.maSan ?: "SQL Server tự sinh")
        current?.let {
            valueRow("Vận hành", when (it.trangThaiVanHanh) {
                "SAN_SANG" -> "Sẵn sàng"
                "BAO_TRI" -> "Bảo trì"
                "TAM_DONG" -> "Tạm đóng"
                else -> it.trangThaiVanHanh
            })
            button("Xem lịch và đổi trạng thái") { navigator.navigateTo(CourtOperationsFragment.forCourt(it.maSan, role)) }
        }

        if (current?.daCoLichSuDat == true) {
            valueRow("Môn", sportLabel ?: current.maMon)
            valueRow("Loại sân", selectedType?.tenLoaiSan ?: current.maLoaiSan)
            paragraph("Sân đã có lịch sử phiếu đặt. Loại sân được giữ nguyên.")
        } else {
            button(sportLabel ?: "Chọn môn thể thao") {
                choose("Môn thể thao", sportOptions.map { it.tenMon }) {
                    val code = sportOptions[it].maMon
                    if (sport != code) type = null
                    sport = code
                    render()
                }
            }
            val availableTypes = options.filter { it.maMon == sport }
            if (sport != null && availableTypes.isEmpty()) paragraph("Môn này chưa có loại sân.")
            if (availableTypes.isNotEmpty()) button(selectedType?.tenLoaiSan ?: "Chọn loại sân") {
                choose("Loại sân", availableTypes.map { it.tenLoaiSan }) {
                    type = availableTypes[it].maLoaiSan
                    render()
                }
            }
        }
        selectedType?.let { valueRow("Sức chứa", "${it.soNguoiMoiBen} người mỗi bên") }

        val nameField = input("Tên sân", name).apply {
            filters = arrayOf(InputFilter.LengthFilter(40))
            doAfterTextChanged { name = it?.toString().orEmpty() }
        }
        input("Địa chỉ (nếu có)", address).apply {
            filters = arrayOf(InputFilter.LengthFilter(250))
            doAfterTextChanged { address = it?.toString().orEmpty() }
        }
        input("Mô tả (nếu có)", description).apply {
            filters = arrayOf(InputFilter.LengthFilter(500))
            doAfterTextChanged { description = it?.toString().orEmpty() }
        }
        if (selectedType != null) button("Lưu sân", primary = true) {
            if (name.isBlank()) {
                nameField.error = "Nhập tên sân."
                return@button
            }
            remote {
                val data = SaveCourt(selectedType.maMon, selectedType.maLoaiSan, name.trim(),
                    address.trim().ifBlank { null }, description.trim().ifBlank { null })
                val result = receive(AdminCourtRepository.save(id, data))
                if (result != null) {
                    if (id == null) createdId = result.maSan
                    fill(result)
                    saved = true
                }
            }
        }
    }

    private fun choose(title: String, choices: List<String>, select: (Int) -> Unit) {
        if (choices.isEmpty()) return
        AlertDialog.Builder(requireContext()).setTitle(title).setItems(choices.toTypedArray()) { _, index ->
            select(index)
        }.setNegativeButton("Quay lại", null).show()
    }

    private fun fill(item: AdminCourt) {
        court = item
        sport = item.maMon
        type = item.maLoaiSan
        name = item.tenSan
        address = item.diaChi.orEmpty()
        description = item.moTa.orEmpty()
        initialized = true
    }

    private fun load() = remote {
        if (sports == null) sports = receive(SportCatalogRepository.sports())
        if (types == null) types = receive(CourtTypeRepository.catalog())
        id?.let { code ->
            court = receive(AdminCourtRepository.detail(code))
            court?.let { if (!initialized || it.daCoLichSuDat && type != it.maLoaiSan) fill(it) }
        }
    }

    private fun <T> receive(result: AuthResult<T>): T? = when (result) {
        is AuthResult.Failure -> { error = result.message; null }
        is AuthResult.Success -> result.data.also { if (it == null) error = AuthRepository.invalidResponse().message }
    }

    private fun remote(action: suspend () -> Unit) {
        if (busy || session.current.role != role) return
        busy = true
        saved = false
        error = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            action()
            busy = false
            if (session.current.role == role) render()
        }
    }

    companion object {
        fun forId(id: String) = EditCourtFragment().apply {
            arguments = Bundle().apply { putString("id", id) }
        }
    }
}
