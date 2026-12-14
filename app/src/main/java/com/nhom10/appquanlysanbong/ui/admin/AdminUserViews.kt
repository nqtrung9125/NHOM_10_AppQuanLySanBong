package com.nhom10.appquanlysanbong.ui.admin

import android.view.LayoutInflater
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AdminAccountItem
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.databinding.ItemQtUserBinding
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.leadingIcon
import com.nhom10.appquanlysanbong.ui.common.statusBadge
import com.nhom10.appquanlysanbong.ui.common.tintBackground

internal fun WorkspaceContent.userCards(
    inflater: LayoutInflater,
    accounts: List<AdminAccountItem>,
    open: (String) -> Unit
) {
    if (accounts.isEmpty()) emptyState("Chưa tìm thấy tài khoản phù hợp.")
    accounts.forEach { account ->
        val item = ItemQtUserBinding.inflate(inflater)
        val name = account.hoTen ?: account.tenDangNhap
        item.qtUserInitial.text = name.trim().substringAfterLast(' ').take(1).uppercase()
        item.qtUserInitial.tintBackground(when (Role.fromDatabase(account.vaiTro)) {
            Role.CUSTOMER -> R.color.warning_text
            Role.ADMIN -> R.color.brand_dark
            else -> R.color.brand
        })
        item.qtUserName.text = name
        item.qtUserRole.text = account.vaiTro.accountRoleLabel()
        item.qtUserIdentity.text = "${account.maTaiKhoan} · ${account.tenDangNhap}"
        item.qtUserIdentity.leadingIcon(R.drawable.ic_person)
        item.qtUserPhone.text = "Số đăng nhập · ${account.soDienThoaiDangNhap ?: "Chưa cung cấp"}"
        item.qtUserEmail.text = "Email · ${account.email ?: "Chưa cung cấp"}"
        item.qtUserStatus.text = account.trangThai.accountStatusLabel()
        item.qtUserStatus.statusBadge(account.trangThai.accountStatusTone())
        item.root.setOnClickListener { open(account.maTaiKhoan) }
        add(item.root)
    }
}

internal fun String.accountRoleLabel(): String = Role.fromDatabase(this)?.label ?: this

internal fun String.accountStatusLabel(): String = when (this) {
    "CHO_DUYET" -> "Chờ duyệt"
    "HOAT_DONG" -> "Hoạt động"
    "TU_CHOI" -> "Từ chối"
    "KHOA" -> "Đã khóa"
    else -> this
}

internal fun String.accountStatusTone(): Tone = when (this) {
    "HOAT_DONG" -> Tone.SUCCESS
    "CHO_DUYET" -> Tone.WARNING
    "TU_CHOI" -> Tone.DANGER
    else -> Tone.NEUTRAL
}
