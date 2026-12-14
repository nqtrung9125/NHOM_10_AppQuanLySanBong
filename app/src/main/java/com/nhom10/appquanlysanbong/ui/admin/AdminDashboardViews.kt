package com.nhom10.appquanlysanbong.ui.admin

import android.content.Context
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AdminAuditEntry
import com.nhom10.appquanlysanbong.data.remote.AdminAuditRepository
import com.nhom10.appquanlysanbong.data.remote.AdminDashboard
import com.nhom10.appquanlysanbong.data.remote.AdminDashboardRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.ui.common.DashboardStat
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.recordInfo
import com.nhom10.appquanlysanbong.ui.common.statistics
import com.nhom10.appquanlysanbong.ui.reception.sqlDateTimeLabel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal class AdminOverviewData {
    var summary: AuthResult<AdminDashboard>? = null
        private set
    var audit: AuthResult<ReceptionPage<AdminAuditEntry>>? = null
        private set

    suspend fun refresh(render: () -> Unit): Unit = coroutineScope {
        launch {
            summary = AdminDashboardRepository.dashboard()
            render()
        }
        launch {
            audit = AdminAuditRepository.list(mapOf("page" to "1", "pageSize" to "3"))
            render()
        }
    }
}

internal fun WorkspaceContent.adminDashboard(
    context: Context,
    data: AdminOverviewData,
    openAudit: (String) -> Unit,
    openAuditList: () -> Unit,
    menu: WorkspaceContent.() -> Unit = {}
) {
    val summary = data.summary
    val totals = when (summary) {
        null -> {
            emptyState("Đang tải thống kê hệ thống…")
            null
        }
        is AuthResult.Failure -> {
            notice(summary.message, Tone.DANGER)
            null
        }
        is AuthResult.Success -> summary.data.also {
            if (it == null) emptyState("Chưa có thống kê hệ thống.")
        }
    }
    if (totals != null) {
        statistics(context,
            DashboardStat(totals.hoatDong.toString(), "Tài khoản hoạt động", icon = R.drawable.ic_people,
                tone = Tone.SUCCESS),
            DashboardStat(totals.khoa.toString(), "Tài khoản đã khóa", icon = R.drawable.ic_lock,
                tone = Tone.DANGER),
            DashboardStat(totals.sanSang.toString(), "Sân sẵn sàng", icon = R.drawable.ic_status_court,
                tone = Tone.SUCCESS),
            DashboardStat(totals.baoTri.toString(), "Sân bảo trì", icon = R.drawable.ic_ql_warning,
                tone = Tone.NEUTRAL)
        )
    }
    menu()
    if (totals != null) {
        card("Nhân viên theo vai trò") {
            valueRow("Lễ tân", totals.leTan.toString())
            valueRow("Quản lý", totals.quanLy.toString())
            valueRow("Quản trị viên", totals.quanTri.toString())
        }
    }
    card("Hoạt động mới nhất") {
        when (val audit = data.audit) {
            null -> paragraph("Đang tải nhật ký…")
            is AuthResult.Failure -> notice(audit.message, Tone.DANGER)
            is AuthResult.Success -> {
                val entries = audit.data?.items.orEmpty()
                if (entries.isEmpty()) paragraph("Chưa có nhật ký hoạt động.")
                entries.forEachIndexed { index, entry ->
                    if (index > 0) divider()
                    heading(adminAuditActionName(entry.hanhDong), 14f)
                    recordInfo(R.drawable.ic_person, entry.nguoiThucHien)
                    recordInfo(R.drawable.ic_status_clock, entry.thoiDiem.sqlDateTimeLabel())
                    button("Xem chi tiết") { openAudit(entry.maNhatKy) }
                }
            }
        }
        button("Xem nhật ký hệ thống") { openAuditList() }
    }

    if (totals != null) {
        card("Tổng quan tài khoản") {
            valueRow("Tổng số tài khoản", totals.taiKhoan.toString(), emphasized = true)
            valueRow("Khách hàng", totals.khach.toString())
            valueRow("Chờ duyệt", totals.choDuyet.toString())
            valueRow("Từ chối", totals.tuChoi.toString())
        }
        card("Danh mục và vận hành") {
            valueRow("Môn thể thao", totals.monTheThao.toString())
            valueRow("Loại sân", totals.loaiSan.toString())
            valueRow("Tổng số sân", totals.san.toString(), emphasized = true)
            valueRow("Sân tạm đóng", totals.tamDong.toString())
        }
        card("Khung giá") {
            valueRow("Đang hiệu lực", totals.giaDangHieuLuc.toString())
            valueRow("Sắp áp dụng", totals.giaSapApDung.toString())
            valueRow("Hết hiệu lực", totals.giaHetHieuLuc.toString())
        }
    }
}
