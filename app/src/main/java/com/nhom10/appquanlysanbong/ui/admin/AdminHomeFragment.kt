package com.nhom10.appquanlysanbong.ui.admin

import android.os.Bundle
import android.text.InputFilter
import android.view.View
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AdminAccountItem
import com.nhom10.appquanlysanbong.data.remote.AdminCourtRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionCourt
import com.nhom10.appquanlysanbong.data.remote.AdminAccountRepository
import com.nhom10.appquanlysanbong.data.remote.AdminAccountSummary
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CourtTypeItem
import com.nhom10.appquanlysanbong.data.remote.CourtTypeRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.StaffAction
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.actionGrid
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.reception.CourtOperationsFragment
import com.nhom10.appquanlysanbong.ui.reception.receptionPageNavigation
import com.nhom10.appquanlysanbong.data.remote.NotificationRepository
import com.nhom10.appquanlysanbong.ui.auth.ChangePasswordFragment
import com.nhom10.appquanlysanbong.ui.notifications.NotificationsFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class AdminHomeFragment : WorkspaceFragment() {
    override val role = Role.ADMIN
    override val home = true
    protected override val tabs = Page.entries.map { StaffTab(it.label, it.icon) }
    private val page get() = Page.entries[selectedTab]
    override val title get() = page.title
    private var overview = AdminOverviewData()
    private var overviewRequest: Job? = null
    private var sports = emptyList<ReceptionSport>()
    private var courtTypes = emptyList<CourtTypeItem>()
    private var courtType: String? = null
    private var liveCourts: List<ReceptionCourt>? = null
    private var courtSearch = ""
    private var operation: String? = null
    private var unreadCount: Int? = null
    private var unreadRequest: Job? = null
    private var catalogRequest: Job? = null
    private var catalogError: String? = null
    private var courtSport: String? = null
    private var userRoleIndex = 0
    private var userSearch = ""
    private var userStatusIndex = 0
    private var userPage = 1
    private var userData: ReceptionPage<AdminAccountItem>? = null
    private var accountSummary: AdminAccountSummary? = null
    private var userError: String? = null
    private var usersLoading = false
    private var userRequest: Job? = null
    private val userStatuses = listOf(null, "CHO_DUYET", "HOAT_DONG", "TU_CHOI", "KHOA")
    private val userRoles = listOf(null) + Role.entries.filter { it != Role.GUEST }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (savedInstanceState != null) {
            courtSport = savedInstanceState.getString("court_sport")
            courtType = savedInstanceState.getString("court_type")
        }
        userRoleIndex = savedInstanceState?.getInt("user_role")?.takeIf { it in userRoles.indices } ?: userRoleIndex
        userStatusIndex = savedInstanceState?.getInt("user_status")?.takeIf { it in userStatuses.indices } ?: userStatusIndex
        userPage = savedInstanceState?.getInt("user_page")?.coerceAtLeast(1) ?: userPage
        userSearch = savedInstanceState?.getString("user_search") ?: userSearch
        super.onViewCreated(view, savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("court_sport", courtSport)
        outState.putString("court_type", courtType)
        outState.putInt("user_role", userRoleIndex)
        outState.putInt("user_status", userStatusIndex)
        outState.putInt("user_page", userPage)
        outState.putString("user_search", userSearch)
    }

    override fun onResume() {
        super.onResume()
        onTabChanged()
    }

    override fun onPause() {
        overviewRequest?.cancel()
        catalogRequest?.cancel()
        unreadRequest?.cancel()
        stopUserRequest()
        super.onPause()
    }

    override fun onTabClick(index: Int) {
        if (index == Page.PRICING.ordinal) navigator.navigateTo(AdminPricesFragment())
        else super.onTabClick(index)
    }

    override fun onTabChanged() {
        overviewRequest?.cancel()
        catalogRequest?.cancel()
        unreadRequest?.cancel()
        if (page != Page.USERS) stopUserRequest()
        when (page) {
            Page.OVERVIEW -> loadOverview()
            Page.USERS -> fetchUsers(refreshSummary = true)
            Page.COURTS -> loadCatalog()
            Page.PROFILE -> {
                unreadCount = null
                render()
                unreadRequest = viewLifecycleOwner.lifecycleScope.launch {
                    val result = NotificationRepository.unreadCount()
                    unreadCount = if (result is AuthResult.Success) result.data else null
                    if (page == Page.PROFILE) render()
                }
            }
            Page.PRICING -> Unit
        }
    }

    private fun loadOverview() {
        if (session.current.role != role) return
        overviewRequest?.cancel()
        overview = AdminOverviewData()
        render()
        overviewRequest = viewLifecycleOwner.lifecycleScope.launch {
            overview.refresh { if (page == Page.OVERVIEW) render() }
        }
    }

    private fun stopUserRequest() {
        userRequest?.cancel()
        userRequest = null
        usersLoading = false
    }

    private fun loadCatalog() {
        catalogRequest?.cancel()
        catalogError = null
        catalogRequest = viewLifecycleOwner.lifecycleScope.launch {
            val sportResult = SportCatalogRepository.sports()
            when (sportResult) {
                is AuthResult.Success -> sports = sportResult.data.orEmpty()
                is AuthResult.Failure -> catalogError = sportResult.message
            }
            when (val result = CourtTypeRepository.catalog()) {
                is AuthResult.Success -> courtTypes = result.data.orEmpty()
                is AuthResult.Failure -> catalogError = result.message
            }
            when (val result = AdminCourtRepository.list()) {
                is AuthResult.Success -> {
                    liveCourts = result.data?.items
                    if (liveCourts == null) catalogError = AuthRepository.invalidResponse().message
                }
                is AuthResult.Failure -> { liveCourts = null; catalogError = result.message }
            }
            if (page == Page.COURTS && session.current.role == role) render()
        }
    }

    override fun WorkspaceContent.content() {
        when (page) {
            Page.OVERVIEW -> {
                adminDashboard(requireContext(), overview,
                    openAudit = { navigator.navigateTo(AdminAuditLogsFragment.forEntry(it)) },
                    openAuditList = { navigator.navigateTo(AdminAuditLogsFragment()) }
                ) { adminMenu() }
                button("Tải lại tổng quan") { loadOverview() }
            }
            Page.COURTS -> {
                button("Quản lý môn thể thao") { navigator.navigateTo(AdminSportsFragment()) }
                button("Quản lý loại sân", primary = true) { navigator.navigateTo(AdminCourtTypesFragment()) }
                button("Xem tình trạng sân thực tế") { navigator.navigateTo(CourtOperationsFragment.forRole(role)) }
                courts()
            }
            Page.PRICING -> button("Quản lý bảng giá", primary = true) {
                navigator.navigateTo(AdminPricesFragment())
            }
            Page.USERS -> users()
            Page.PROFILE -> staffAccount {
                button("Tổng quan hệ thống") { navigator.navigateTo(AdminOverviewFragment()) }
                button("Thông tin cá nhân") { navigator.navigateTo(AdminOverviewFragment.profile()) }
                button("Nhật ký hệ thống") { navigator.navigateTo(AdminAuditLogsFragment()) }
                val notices = unreadCount?.takeIf { it > 0 }?.let { "Thông báo ($it chưa đọc)" } ?: "Thông báo"
                button(notices) { navigator.navigateTo(NotificationsFragment.forAdmin()) }
                button("Đổi mật khẩu") { navigator.navigateTo(ChangePasswordFragment()) }
            }
        }
    }

    private fun WorkspaceContent.adminMenu() {
        actionGrid(requireContext(), "Quản trị hệ thống",
            StaffAction("Tài khoản", R.drawable.ic_people, "Tìm, duyệt và khóa tài khoản") {
                openTab(Page.USERS.ordinal)
            },
            StaffAction("Nhân viên", R.drawable.ic_lt_nav_account, "Phân quyền nhân viên") {
                navigator.navigateTo(AdminEmployeesFragment())
            },
            StaffAction("Môn thể thao", R.drawable.ic_ball, "Quản lý danh mục bộ môn") {
                navigator.navigateTo(AdminSportsFragment())
            },
            StaffAction("Loại sân", R.drawable.ic_court_thumb, "Sức chứa và phân loại sân") {
                navigator.navigateTo(AdminCourtTypesFragment())
            },
            StaffAction("Sân", R.drawable.ic_status_court, "Thông tin và vận hành sân") {
                openTab(Page.COURTS.ordinal)
            },
            StaffAction("Bảng giá", R.drawable.ic_status_money, "Mức giá theo khung giờ") {
                navigator.navigateTo(AdminPricesFragment())
            },
            StaffAction("Nhật ký", R.drawable.ic_history, "Tra cứu hoạt động hệ thống") {
                navigator.navigateTo(AdminAuditLogsFragment())
            }
        )
    }

    private fun WorkspaceContent.sportFilter(selected: String?, onSelect: (String?) -> Unit) {
        filters(requireContext(), listOf("Mọi môn") + sports.map { it.tenMon },
            sports.indexOfFirst { it.maMon == selected } + 1) {
            onSelect(sports.getOrNull(it - 1)?.maMon)
            render()
        }
    }

    private fun WorkspaceContent.users() {
        button("Phân quyền nhân viên") { navigator.navigateTo(AdminEmployeesFragment()) }
        if (usersLoading) {
            emptyState("Đang tải tài khoản…")
            return
        }
        val context = requireContext()
        accountSummary?.let { summary ->
            card("Tổng quan tài khoản") {
                valueRow("Tổng số tài khoản", summary.tong.toString())
                valueRow("Chờ duyệt", summary.choDuyet.toString())
                valueRow("Hoạt động", summary.hoatDong.toString())
                valueRow("Từ chối", summary.tuChoi.toString())
                valueRow("Đã khóa", summary.khoa.toString())
            }
        }
        userError?.let { notice(it, WorkspaceContent.Tone.DANGER) }
        val search = input("Mã, họ tên, số điện thoại hoặc tên đăng nhập", userSearch).apply {
            filters = arrayOf(InputFilter.LengthFilter(100))
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_lt_search, 0, 0, 0)
            compoundDrawablePadding = resources.getDimensionPixelSize(R.dimen.space_s)
        }
        button("Tìm tài khoản", primary = true) { submitSearch(search.text.toString()) }
        button("Tải lại") {
            userSearch = search.text.toString().trim()
            userPage = 1
            fetchUsers(refreshSummary = true)
        }
        filters(context, userRoles.map { it?.label ?: "Mọi vai trò" }, userRoleIndex) {
            userRoleIndex = it
            submitSearch(search.text.toString())
        }
        filters(context, userStatuses.map { it?.accountStatusLabel() ?: "Mọi trạng thái" }, userStatusIndex) {
            userStatusIndex = it
            submitSearch(search.text.toString())
        }
        val data = userData ?: return
        userCards(layoutInflater, data.items) { navigator.navigateTo(AdminAccountDetailsFragment.forAccount(it)) }
        receptionPageNavigation(data.page, data.hasMore) {
            userPage = it
            fetchUsers()
            scrollToTop()
        }
    }

    private fun submitSearch(query: String) {
        userSearch = query.trim()
        userPage = 1
        fetchUsers()
    }

    private fun fetchUsers(refreshSummary: Boolean = false) {
        if (usersLoading || page != Page.USERS || session.current.role != role) return
        usersLoading = true
        userData = null
        userError = null
        if (refreshSummary) accountSummary = null
        render()
        userRequest = viewLifecycleOwner.lifecycleScope.launch {
            val keyword = userSearch.takeIf(String::isNotBlank)
            val filterRole = userRoles[userRoleIndex]?.databaseValue
            val status = userStatuses[userStatusIndex]
            var rows = AdminAccountRepository.accounts(keyword, filterRole, status, userPage)
            if (userPage > 1 && rows is AuthResult.Success && rows.data?.items?.isEmpty() == true) {
                userPage = 1
                rows = AdminAccountRepository.accounts(keyword, filterRole, status, userPage)
            }
            userData = receiveUsers(rows)
            if (refreshSummary && session.current.role == role) {
                val listError = userError
                accountSummary = receiveUsers(AdminAccountRepository.summary())
                if (listError != null) userError = listError
            }
            usersLoading = false
            if (session.current.role == role && page == Page.USERS) render()
        }
    }

    private fun <T> receiveUsers(result: AuthResult<T>): T? = when (result) {
        is AuthResult.Failure -> { userError = result.message; null }
        is AuthResult.Success -> result.data.also {
            if (it == null) userError = AuthRepository.invalidResponse().message
        }
    }

    private fun WorkspaceContent.courts() {
        catalogError?.let { notice(it) }
        button("Thêm sân") { navigator.navigateTo(EditCourtFragment()) }
        button("Tải lại") { loadCatalog() }
        val search = input("Tìm theo tên hoặc mã sân", courtSearch)
        button("Tìm sân") {
            courtSearch = search.text.toString().trim()
            render()
        }
        sportFilter(courtSport) {
            courtSearch = search.text.toString().trim()
            courtSport = it
            courtType = null
        }
        val types = courtTypes.filter { courtSport == null || it.maMon == courtSport }
        filters(requireContext(), listOf("Mọi loại sân") + types.map { it.tenLoaiSan },
            types.indexOfFirst { it.maLoaiSan == courtType } + 1) {
            courtSearch = search.text.toString().trim()
            courtType = types.getOrNull(it - 1)?.maLoaiSan
            render()
        }
        val statuses = listOf(null, "SAN_SANG", "BAO_TRI", "TAM_DONG")
        filters(requireContext(), statuses.map { it?.let(::operationLabel) ?: "Mọi trạng thái" },
            statuses.indexOf(operation)) {
            courtSearch = search.text.toString().trim()
            operation = statuses[it]
            render()
        }
        val data = liveCourts
        if (data == null) {
            if (catalogError == null) emptyState("Đang tải danh mục sân…")
            return
        }
        val visible = data.filter {
            (courtSport == null || it.maMon == courtSport) &&
                (courtType == null || it.maLoaiSan == courtType) &&
                (operation == null || it.trangThaiVanHanh == operation) &&
                (it.tenSan.contains(courtSearch, ignoreCase = true) || it.maSan.contains(courtSearch, ignoreCase = true))
        }
        if (visible.isEmpty()) emptyState("Chưa có sân phù hợp.")
        visible.forEach { court ->
            val operationTone = if (court.trangThaiVanHanh == "SAN_SANG") Tone.SUCCESS else Tone.NEUTRAL
            recordCard(requireContext(), court.tenSan, operationLabel(court.trangThaiVanHanh), operationTone) {
                valueRow("Mã sân", court.maSan, icon = R.drawable.ic_status_court)
                valueRow("Môn và loại sân", "${court.tenMon} · ${court.tenLoaiSan}")
                valueRow("Sức chứa", "${court.soNguoiMoiBen} người mỗi bên")
                when (court.tinhTrangLich) {
                    "DANG_SU_DUNG" -> badge("Đang sử dụng", Tone.INFO)
                    "CO_LICH" -> badge("Có lịch", Tone.INFO)
                    else -> badge("Trống hiện tại", if (court.trangThaiVanHanh == "SAN_SANG") Tone.SUCCESS else Tone.NEUTRAL)
                }
                actionRow("Xem và sửa sân", { navigator.navigateTo(EditCourtFragment.forId(court.maSan)) },
                    "Xem lịch và đổi trạng thái") {
                    navigator.navigateTo(CourtOperationsFragment.forCourt(court.maSan, role))
                }
            }
        }
    }

    private fun operationLabel(status: String) = when (status) {
        "SAN_SANG" -> "Sẵn sàng"
        "BAO_TRI" -> "Bảo trì"
        "TAM_DONG" -> "Tạm đóng"
        else -> status
    }

    private enum class Page(val label: String, val title: String, val icon: Int) {
        OVERVIEW("Tổng quan", "Tổng quan hệ thống", R.drawable.ic_home),
        COURTS("Sân", "Quản lý sân", R.drawable.ic_ball),
        PRICING("Bảng giá", "Bảng giá theo sân", R.drawable.ic_info),
        USERS("Người dùng", "Tài khoản và vai trò", R.drawable.ic_people),
        PROFILE("Cá nhân", "Tài khoản quản trị", R.drawable.ic_person)
    }
}
