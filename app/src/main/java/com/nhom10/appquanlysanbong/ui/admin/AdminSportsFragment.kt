package com.nhom10.appquanlysanbong.ui.admin

import android.os.Bundle
import android.text.InputFilter
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AdminSport
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class AdminSportsFragment : WorkspaceFragment() {
    override val role = Role.ADMIN
    override val title = "Danh mục môn thể thao"
    private var createdId: String? = null
    private val id get() = createdId ?: arguments?.getString("sport")
    private val creating get() = arguments?.getBoolean("create") == true

    private var keyword = ""
    private var page = 1
    private var rows: ReceptionPage<AdminSport>? = null
    private var detail: AdminSport? = null
    private var codeInput = ""
    private var titleInput = ""
    private var saved = false
    private var busy = false
    private var error: String? = null
    private var request: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createdId = savedInstanceState?.getString("createdId")
        keyword = savedInstanceState?.getString("keyword").orEmpty()
        page = savedInstanceState?.getInt("page", 1) ?: 1
        codeInput = savedInstanceState?.getString("code").orEmpty()
        titleInput = savedInstanceState?.getString("name").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("createdId", createdId)
        outState.putString("keyword", keyword)
        outState.putInt("page", page)
        outState.putString("code", codeInput)
        outState.putString("name", titleInput)
    }

    override fun onResume() {
        super.onResume()
        if (!creating || id != null) load()
    }

    override fun onPause() {
        request?.cancel()
        busy = false
        super.onPause()
    }

    override fun WorkspaceContent.content() {
        if (busy) {
            emptyState("Đang xử lý danh mục môn thể thao…")
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        if (saved) notice("Đã lưu danh mục môn thể thao.", Tone.SUCCESS)
        if (id == null && !creating) listContent()
        else editor(detail)
    }

    private fun WorkspaceContent.listContent() {
        val search = input("Tìm theo mã hoặc tên môn", keyword).apply {
            filters = arrayOf(InputFilter.LengthFilter(100))
        }
        button("Tìm môn thể thao") {
            keyword = search.text.toString().trim()
            page = 1
            load()
        }
        button("Thêm môn thể thao", primary = true) {
            navigator.navigateTo(AdminSportsFragment().apply {
                arguments = Bundle().apply { putBoolean("create", true) }
            })
        }
        button("Tải lại") { load() }
        val list = rows ?: return
        if (list.items.isEmpty()) emptyState("Chưa tìm thấy môn thể thao phù hợp.")
        list.items.forEach { sport ->
            card(sport.tenMon) {
                sportInfo(sport)
                button("Xem và sửa tên") {
                    navigator.navigateTo(AdminSportsFragment().apply {
                        arguments = Bundle().apply { putString("sport", sport.maMon) }
                    })
                }
            }
        }
        receptionPageNavigation(list.page, list.hasMore) {
            page = it
            load()
            scrollToTop()
        }
    }

    private fun WorkspaceContent.editor(sport: AdminSport?) {
        if (id != null && sport == null) {
            button("Tải lại") { load() }
            return
        }
        val codeField = if (sport == null) input("Mã môn", codeInput).apply {
            filters = arrayOf(InputFilter.LengthFilter(20))
            doAfterTextChanged { codeInput = it?.toString().orEmpty() }
        } else {
            card(sport.tenMon) { sportInfo(sport) }
            null
        }
        val nameField = input("Tên môn", titleInput).apply {
            filters = arrayOf(InputFilter.LengthFilter(60))
            doAfterTextChanged { titleInput = it?.toString().orEmpty() }
        }
        button(if (sport == null) "Thêm môn" else "Lưu tên môn", primary = true) {
            val code = sport?.maMon ?: codeInput.trim()
            val name = titleInput.trim()
            if (code.isBlank()) {
                codeField?.error = "Nhập mã môn thể thao."
                return@button
            }
            if (name.isBlank()) {
                nameField.error = "Nhập tên môn thể thao."
                return@button
            }
            remote {
                val updated = receive(SportCatalogRepository.save(sport?.maMon, code, name))
                if (updated != null) {
                    if (creating) createdId = updated.maMon
                    detail = updated
                    titleInput = updated.tenMon
                    saved = true
                }
            }
        }
    }

    private fun WorkspaceContent.sportInfo(sport: AdminSport) {
        valueRow("Mã môn", sport.maMon)
        valueRow("Loại sân", sport.soLoaiSan.toString())
        valueRow("Sân", sport.soSan.toString())
    }

    private fun load() = remote {
        val sportId = detail?.maMon ?: id
        if (sportId == null) rows = receive(SportCatalogRepository.list(keyword.takeIf(String::isNotBlank), page))
        else {
            detail = receive(SportCatalogRepository.detail(sportId))
            if (titleInput.isBlank()) titleInput = detail?.tenMon.orEmpty()
        }
    }

    private fun <T> receive(result: AuthResult<T>): T? = when (result) {
        is AuthResult.Failure -> { error = result.message; null }
        is AuthResult.Success -> result.data.also { if (it == null) error = AuthRepository.invalidResponse().message }
    }

    private fun remote(block: suspend () -> Unit) {
        if (busy || session.current.role != role) return
        error = null
        saved = false
        busy = true
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            block()
            busy = false
            if (session.current.role == role) render()
        }
    }
}
