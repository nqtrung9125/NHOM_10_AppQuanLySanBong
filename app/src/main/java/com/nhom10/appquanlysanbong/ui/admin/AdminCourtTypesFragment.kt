package com.nhom10.appquanlysanbong.ui.admin

import android.os.Bundle
import android.text.InputFilter
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CourtTypeCourt
import com.nhom10.appquanlysanbong.data.remote.CourtTypeItem
import com.nhom10.appquanlysanbong.data.remote.CourtTypePrice
import com.nhom10.appquanlysanbong.data.remote.CourtTypeRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.ui.reception.sqlDateLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class AdminCourtTypesFragment : WorkspaceFragment() {
    override val title = "Danh mục loại sân"
    override val role = Role.ADMIN
    private var createdId: String? = null
    private val id get() = createdId ?: arguments?.getString("id")
    private val creating get() = id == null && arguments?.getBoolean("create") == true

    private var sports: List<ReceptionSport>? = null
    private var sport: String? = null
    private var search = ""
    private var page = 1
    private var list: ReceptionPage<CourtTypeItem>? = null
    private var detail: CourtTypeItem? = null
    private var courts: ReceptionPage<CourtTypeCourt>? = null
    private var prices: ReceptionPage<CourtTypePrice>? = null
    private var editing = false
    private var name = ""
    private var players = ""
    private var dimensions = ""
    private var busy = false
    private var error: String? = null
    private var saved = false
    private var request: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createdId = savedInstanceState?.getString("created")
        sport = savedInstanceState?.getString("sport") ?: arguments?.getString("sport")
        search = savedInstanceState?.getString("search").orEmpty()
        page = savedInstanceState?.getInt("page", 1) ?: 1
        editing = savedInstanceState?.getBoolean("editing") ?: false
        name = savedInstanceState?.getString("name").orEmpty()
        players = savedInstanceState?.getString("players").orEmpty()
        dimensions = savedInstanceState?.getString("dimensions").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("created", createdId)
        outState.putString("sport", sport)
        outState.putString("search", search)
        outState.putInt("page", page)
        outState.putBoolean("editing", editing)
        outState.putString("name", name)
        outState.putString("players", players)
        outState.putString("dimensions", dimensions)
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
            emptyState("Đang xử lý danh mục loại sân…")
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        if (saved) notice("Đã lưu loại sân.", Tone.SUCCESS)
        button("Tải lại") { load() }
        when {
            creating -> if (sports != null) form(null)
            id != null -> detail?.let { if (editing) form(it) else showDetail(it) }
            else -> showList()
        }
    }

    private fun WorkspaceContent.showList() {
        val query = input("Tên hoặc mã loại sân", search).apply {
            filters = arrayOf(InputFilter.LengthFilter(100))
        }
        button("Tìm loại sân") {
            search = query.text.toString().trim()
            page = 1
            load()
        }
        sports?.let { options ->
            button("Môn · ${options.find { it.maMon == sport }?.tenMon ?: "Tất cả"}") {
                chooseSport(options, includeAll = true) { code ->
                    sport = code
                    search = query.text.toString().trim()
                    page = 1
                    load()
                }
            }
        }
        button("Thêm loại sân", primary = true) {
            val selectedSport = sport
            navigator.navigateTo(AdminCourtTypesFragment().apply {
                arguments = Bundle().apply {
                    putBoolean("create", true)
                    putString("sport", selectedSport)
                }
            })
        }
        val result = list ?: return
        if (result.items.isEmpty()) emptyState("Chưa tìm thấy loại sân phù hợp.")
        result.items.forEach { item ->
            card(item.tenLoaiSan) {
                summary(item)
                button("Xem chi tiết") { navigator.navigateTo(forType(item.maLoaiSan)) }
            }
        }
        receptionPageNavigation(result.page, result.hasMore) {
            page = it
            load()
            scrollToTop()
        }
    }

    private fun WorkspaceContent.showDetail(item: CourtTypeItem) {
        card(item.tenLoaiSan) {
            summary(item)
            button("Chỉnh sửa", primary = true) {
                name = item.tenLoaiSan
                players = item.soNguoiMoiBen.toString()
                dimensions = item.kichThuoc.orEmpty()
                error = null
                saved = false
                editing = true
                render()
            }
        }
        button("Xem các sân thuộc loại này") { loadCourts(item.maLoaiSan, 1) }
        courts?.let { data ->
            card("Sân thực tế") {
                if (data.items.isEmpty()) paragraph("Chưa có sân thuộc loại này.")
                data.items.forEach { valueRow("${it.tenSan} · ${it.maSan}", statusLabel(it.trangThaiVanHanh)) }
                receptionPageNavigation(data.page, data.hasMore) { loadCourts(item.maLoaiSan, it) }
            }
        }
        button("Xem các khung giá") { loadPrices(item.maLoaiSan, 1) }
        button("Quản lý bảng giá") { navigator.navigateTo(AdminPricesFragment.forType(item.maLoaiSan)) }
        prices?.let { data ->
            card("Khung giá") {
                if (data.items.isEmpty()) paragraph("Chưa có bảng giá thuộc loại này.")
                data.items.forEach {
                    valueRow("${priceDay(it.loaiNgay)} · ${it.gioBatDau.take(5)}–${it.gioKetThuc.take(5)}",
                        "${it.donGiaGio.vnd()}/giờ")
                    paragraph("${it.maGia} · Từ ${it.hieuLucTu.sqlDateLabel()}" +
                        (it.hieuLucDen?.let { to -> " đến ${to.sqlDateLabel()}" } ?: ""))
                }
                receptionPageNavigation(data.page, data.hasMore) { loadPrices(item.maLoaiSan, it) }
            }
        }
    }

    private fun WorkspaceContent.form(item: CourtTypeItem?) {
        if (item != null) {
            valueRow("Mã loại sân", item.maLoaiSan)
            valueRow("Môn thể thao", item.tenMon)
        } else {
            val options = sports.orEmpty()
            if (options.isEmpty()) {
                emptyState("Thêm môn thể thao trước khi tạo loại sân.")
                return
            }
            button(options.find { it.maMon == sport }?.tenMon ?: "Chọn môn thể thao") {
                chooseSport(options, includeAll = false) { sport = it; render() }
            }
        }
        val names = input("Tên loại sân", name).apply {
            filters = arrayOf(InputFilter.LengthFilter(40))
            doAfterTextChanged { name = it?.toString().orEmpty() }
        }
        val counts = input("Số người mỗi bên", players, numeric = true).apply {
            filters = arrayOf(InputFilter.LengthFilter(3))
            doAfterTextChanged { players = it?.toString().orEmpty() }
        }
        input("Kích thước (nếu có)", dimensions).apply {
            filters = arrayOf(InputFilter.LengthFilter(50))
            doAfterTextChanged { dimensions = it?.toString().orEmpty() }
        }
        if (item == null && sports.orEmpty().none { it.maMon == sport }) return
        button("Lưu loại sân", primary = true) {
            val title = name.trim()
            val count = players.toIntOrNull()
            if (title.isBlank()) {
                names.error = "Nhập tên loại sân."
                return@button
            }
            if (count == null || count !in 1..255) {
                counts.error = "Nhập từ 1 đến 255 người mỗi bên."
                return@button
            }
            remote {
                val size = dimensions.trim().ifBlank { null }
                val response = if (item == null) {
                    CourtTypeRepository.create(requireNotNull(sport), title, count, size)
                } else CourtTypeRepository.update(item.maLoaiSan, title, count, size)
                receive(response)?.let {
                    if (item == null) createdId = it.maLoaiSan
                    detail = it
                    editing = false
                    saved = true
                }
            }
        }
        if (item != null) button("Hủy chỉnh sửa") {
            editing = false
            error = null
            render()
        }
    }

    private fun WorkspaceContent.summary(item: CourtTypeItem) {
        valueRow("Mã loại sân", item.maLoaiSan)
        valueRow("Môn", item.tenMon)
        valueRow("Số người mỗi bên", item.soNguoiMoiBen.toString())
        valueRow("Kích thước", item.kichThuoc ?: "Chưa cung cấp")
        valueRow("Số sân", item.soSan.toString())
        valueRow("Số khung giá", item.soKhungGia.toString())
    }

    private fun chooseSport(sports: List<ReceptionSport>, includeAll: Boolean, select: (String?) -> Unit) {
        val options = if (includeAll) listOf(null) + sports else sports
        AlertDialog.Builder(requireContext()).setTitle("Môn thể thao")
            .setItems(options.map { it?.tenMon ?: "Tất cả" }.toTypedArray()) { _, index -> select(options[index]?.maMon) }
            .setNegativeButton("Quay lại", null).show()
    }

    private fun load() = remote {
        val type = id
        if (type != null) detail = receive(CourtTypeRepository.detail(type))
        else {
            if (sports == null) sports = receive(SportCatalogRepository.sports())
            if (!creating) list = receive(CourtTypeRepository.list(search.takeIf(String::isNotBlank), sport, page))
        }
    }

    private fun loadCourts(id: String, page: Int) = remote { courts = receive(CourtTypeRepository.courts(id, page)) }
    private fun loadPrices(id: String, page: Int) = remote { prices = receive(CourtTypeRepository.prices(id, page)) }

    private fun <T> receive(result: AuthResult<T>): T? = when (result) {
        is AuthResult.Failure -> { error = result.message; null }
        is AuthResult.Success -> result.data.also {
            if (it == null) error = AuthRepository.invalidResponse().message
        }
    }

    private fun remote(action: suspend () -> Unit) {
        if (busy || session.current.role != role) return
        busy = true
        error = null
        saved = false
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            action()
            busy = false
            if (session.current.role == role) render()
        }
    }

    private fun statusLabel(status: String) = when (status) {
        "SAN_SANG" -> "Sẵn sàng"
        "BAO_TRI" -> "Bảo trì"
        "TAM_DONG" -> "Tạm đóng"
        else -> status
    }

    private fun priceDay(type: String) = when (type) {
        "THUONG" -> "Ngày thường"
        "CUOI_TUAN" -> "Cuối tuần"
        "LE" -> "Ngày lễ"
        else -> type
    }

    companion object {
        fun forType(id: String) = AdminCourtTypesFragment().apply {
            arguments = Bundle().apply { putString("id", id) }
        }
    }
}
