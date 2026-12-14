package com.nhom10.appquanlysanbong.data.session

enum class Role(val label: String, val databaseValue: String?) {
    GUEST("Khách vãng lai", null),
    CUSTOMER("Khách hàng", "KHACH"),
    RECEPTION("Nhân viên lễ tân", "LE_TAN"),
    MANAGER("Nhân viên quản lý", "QUAN_LY"),
    ADMIN("Quản trị viên", "QUAN_TRI");

    companion object {
        fun fromDatabase(value: String?): Role? =
            value?.let { code -> entries.firstOrNull { it.databaseValue == code } }
    }
}

data class Actor(
    val id: String,
    val name: String,
    val role: Role,
    val phone: String = "",
    val profileId: String? = null,
    val email: String? = null,
    val vneidStatus: String? = null,
    val address: String? = null
)
