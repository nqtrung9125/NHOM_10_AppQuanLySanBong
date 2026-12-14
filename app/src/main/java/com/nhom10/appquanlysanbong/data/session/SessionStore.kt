package com.nhom10.appquanlysanbong.data.session

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

object SessionStore {
    private class Login(val token: String, val actor: Actor, val deadline: Long)

    private val guest = Actor("guest", Role.GUEST.label, Role.GUEST)
    private val handler = Handler(Looper.getMainLooper())
    private val needsLogin = MutableStateFlow(false)
    private var login: Login? = null
    private val expiry = Runnable { expireIfNeeded() }

    internal val processId: String = UUID.randomUUID().toString()
    val reauthentication = needsLogin.asStateFlow()

    val current: Actor
        @Synchronized get() {
            expireIfNeeded()
            return login?.actor ?: guest
        }

    internal val accessToken: String?
        @Synchronized get() {
            expireIfNeeded()
            return login?.token
        }

    @Synchronized
    internal fun establish(token: String, actor: Actor, expiresIn: Int) {
        val delay = expiresIn * 1000L
        login = Login(token, actor, SystemClock.elapsedRealtime() + delay)
        needsLogin.value = false
        handler.removeCallbacks(expiry)
        handler.postDelayed(expiry, delay)
    }

    @Synchronized
    internal fun refresh(token: String, actor: Actor, expectedActor: Actor? = null) {
        val previous = login ?: return
        if (previous.token == token && (expectedActor == null || previous.actor === expectedActor))
            login = Login(token, actor, previous.deadline)
    }

    @Synchronized
    internal fun invalidate(token: String) {
        if (login?.token != token) return
        signOut()
        needsLogin.value = true
    }

    @Synchronized
    fun signOut() {
        login = null
        needsLogin.value = false
        handler.removeCallbacks(expiry)
    }

    @Synchronized
    internal fun signOutIfCurrent(token: String): Boolean {
        if (login?.token != token) return false
        signOut()
        return true
    }

    @Synchronized
    internal fun expireIfNeeded() {
        val active = login ?: return
        if (SystemClock.elapsedRealtime() >= active.deadline) invalidate(active.token)
    }

    internal fun consumeReauthentication(): Boolean = needsLogin.compareAndSet(expect = true, update = false)
}
