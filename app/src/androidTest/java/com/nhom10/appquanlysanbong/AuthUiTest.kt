package com.nhom10.appquanlysanbong

import android.os.SystemClock
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.hasErrorText
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.LoginRequest
import com.nhom10.appquanlysanbong.data.session.Actor
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.ui.admin.AdminHomeFragment
import com.nhom10.appquanlysanbong.ui.management.ManagerHomeFragment
import com.nhom10.appquanlysanbong.ui.reception.ReceptionHomeFragment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class AuthUiTest {
    @Test
    fun registrationLoginRecreationAndLogoutAgainstSqlServer() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("authIntegration") == "true")
        val phone = "089" + Random.nextInt(1_000_000, 9_999_999)
        val password = "AuthUi" + Random.nextInt(1_000_000, 9_999_999)
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            awaitView(activity, R.id.btnPrimary)
            onView(withId(R.id.btnPrimary)).perform(click())
            awaitView(activity, R.id.edtRegPhone)
            onView(withId(R.id.btnRegister)).perform(scrollTo(), click())
            onView(withId(R.id.edtRegPhone)).check(matches(hasErrorText("Số điện thoại phải gồm 10 chữ số và bắt đầu bằng 0.")))
            type(R.id.edtFullName, "Khách kiểm thử Android")
            type(R.id.edtRegPhone, phone)
            type(R.id.edtRegPassword, password)
            type(R.id.edtConfirmPassword, password)
            onView(withId(R.id.btnRegister)).perform(scrollTo(), click())
            awaitView(activity, R.id.edtPhone)
            onView(withId(R.id.edtPhone)).check(matches(withText(phone)))
            onView(withId(R.id.edtPassword)).check(matches(withText("")))
            assertEquals(Role.GUEST, SessionStore.current.role)

            type(R.id.edtPassword, password)
            onView(withId(R.id.btnLogin)).perform(scrollTo(), click())
            awaitRole(Role.CUSTOMER)
            activity.recreate()
            awaitRole(Role.CUSTOMER)
            assertEquals(phone, SessionStore.current.phone)
            awaitView(activity, R.id.navAccount)
            onView(withId(R.id.navAccount)).perform(click())
            awaitView(activity, R.id.row_logout)
            onView(withId(R.id.row_logout)).perform(scrollTo(), click())
            onView(withId(android.R.id.button1)).perform(click())
            awaitRole(Role.GUEST)
            awaitView(activity, R.id.btnPrimary)
            activity.onActivity { assertEquals(0, it.supportFragmentManager.backStackEntryCount) }
        }
    }

    @Test
    fun staffLoginOpensTheCorrectWorkspace() {
        val args = InstrumentationRegistry.getArguments()
        val identifiers = (args.getString("authStaffIdentifiers") ?: args.getString("authStaffPhones"))
            .orEmpty().split(',')
        val password = args.getString("authStaffPassword").orEmpty()
        assumeTrue(identifiers.size == 3 && password.isNotEmpty())
        val workspaces = listOf(
            Role.RECEPTION to ReceptionHomeFragment::class.java,
            Role.MANAGER to ManagerHomeFragment::class.java,
            Role.ADMIN to AdminHomeFragment::class.java
        )
        for ((index, workspace) in workspaces.withIndex()) {
            val (role, fragmentClass) = workspace
            ActivityScenario.launch(MainActivity::class.java).use { activity ->
                awaitView(activity, R.id.btnOutline)
                onView(withId(R.id.btnOutline)).perform(click())
                awaitView(activity, R.id.edtPhone)
                type(R.id.edtPhone, identifiers[index])
                type(R.id.edtPassword, password)
                onView(withId(R.id.btnLogin)).perform(scrollTo(), click())
                awaitRole(role)
                awaitView(activity, R.id.workspaceContent)
                activity.onActivity { host ->
                    val current = host.supportFragmentManager.findFragmentById(R.id.fragment_container)
                    assertEquals(fragmentClass, current?.javaClass)
                }
            }
        }
    }

    @Test
    fun unauthorizedResponseClearsTheSessionAndOpensLogin() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("authIntegration") == "true")
        SessionStore.establish("invalid-test-token", Actor("TK_TEST", "Kiểm thử", Role.CUSTOMER), 7200)
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            awaitView(activity, R.id.edtPhone)
            awaitRole(Role.GUEST)
        }
    }

    @Test
    fun backendUnavailableReturnsNetworkErrorWithoutSession() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("authOffline") == "true")
        val result = runBlocking { AuthRepository.login(LoginRequest("0900000000", "Kiểm thử mạng")) }
        assertTrue(result is AuthResult.Failure && result.code == "NETWORK")
        assertEquals(Role.GUEST, SessionStore.current.role)
    }

    private fun type(id: Int, text: String) {
        onView(withId(id)).perform(scrollTo(), replaceText(text))
    }

    private fun awaitView(activity: ActivityScenario<MainActivity>, id: Int) {
        val deadline = SystemClock.elapsedRealtime() + 30_000L
        while (true) {
            var visible = false
            var name = ""
            activity.onActivity {
                visible = it.findViewById<View>(id)?.isShown == true
                name = it.resources.getResourceEntryName(id)
            }
            if (visible) return
            check(SystemClock.elapsedRealtime() < deadline) {
                var screen = ""
                activity.onActivity { host ->
                    screen = host.supportFragmentManager.findFragmentById(R.id.fragment_container)?.javaClass?.simpleName.orEmpty()
                }
                "Không thấy $name trong $screen. Vai trò " + SessionStore.current.role + ", yêu cầu đăng nhập " + SessionStore.reauthentication.value
            }
            SystemClock.sleep(200)
        }
    }

    private fun awaitRole(role: Role) {
        val deadline = SystemClock.elapsedRealtime() + 30_000L
        while (SessionStore.current.role != role && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(200)
        assertEquals(role, SessionStore.current.role)
    }
}
