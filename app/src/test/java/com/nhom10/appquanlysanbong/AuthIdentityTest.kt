package com.nhom10.appquanlysanbong

import com.nhom10.appquanlysanbong.data.remote.User
import com.nhom10.appquanlysanbong.data.session.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthIdentityTest {
    @Test
    fun acceptsAnActiveAccountWithoutAPhoneNumber() {
        val actor = User("TK_DB", "Quản trị viên", null, "QUAN_TRI", "HOAT_DONG",
            null, null, null).toActor()
        assertEquals(Role.ADMIN, actor?.role)
        assertEquals("", actor?.phone)
    }

    @Test
    fun mapsDatabaseRolesAndKeepsAccountIdentity() {
        for ((code, expected) in mapOf(
            "KHACH" to Role.CUSTOMER,
            "LE_TAN" to Role.RECEPTION,
            "QUAN_LY" to Role.MANAGER,
            "QUAN_TRI" to Role.ADMIN
        )) {
            val actor = User("TK_DB", "Tên thật", "0901000111", code, "HOAT_DONG",
                null, "HS_DB", null).toActor()
            assertEquals(expected, actor?.role)
            assertEquals("TK_DB", actor?.id)
            assertEquals("HS_DB", actor?.profileId)
        }
        assertNull(User("TK_DB", "Tên thật", "0901000111", "GUEST", "HOAT_DONG",
            null, null, null).toActor())
        assertNull(User("TK_DB", "Tên thật", "0901000111", "KHACH", "KHOA",
            null, null, null).toActor())
    }
}
