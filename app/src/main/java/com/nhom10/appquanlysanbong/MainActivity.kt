package com.nhom10.appquanlysanbong

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.ActivityMainBinding
import com.nhom10.appquanlysanbong.ui.auth.LoginFragment
import com.nhom10.appquanlysanbong.ui.splash.SplashFragment
import kotlinx.coroutines.launch

/** Host các Fragment. Việc chọn màn gốc theo phiên nằm ở ActorNavigation. */
class MainActivity : AppCompatActivity(), Navigator {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        SessionStore.expireIfNeeded()
        val state = savedInstanceState?.takeIf {
            it.getString("auth_process") == SessionStore.processId && !SessionStore.reauthentication.value
        }
        super.onCreate(state)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            binding.statusBarSpacer.layoutParams.height = bars.top
            binding.statusBarSpacer.requestLayout()
            v.setPadding(bars.left, 0, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }

        if (state == null) {
            navigateTo(SplashFragment(), addToBackStack = false)
        }
        removeLegacyAuth()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                SessionStore.expireIfNeeded()
                launch { AuthRepository.refreshAccount() }
                SessionStore.reauthentication.collect { required ->
                    if (required && SessionStore.consumeReauthentication()) {
                        Toast.makeText(this@MainActivity, R.string.auth_session_expired, Toast.LENGTH_LONG).show()
                        navigateAsRoot(LoginFragment())
                    }
                }
            }
        }
    }

    private fun removeLegacyAuth() {
        getSharedPreferences("actor_session", MODE_PRIVATE).let {
            if (it.contains("phone")) it.edit().remove("phone").apply()
        }
        getSharedPreferences("court_demo_v1", MODE_PRIVATE).let {
            if (it.contains("demo_accounts")) it.edit().remove("demo_accounts").apply()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("auth_process", SessionStore.processId)
    }

    override fun onDestroy() {
        if (isFinishing) {
            SessionStore.signOut()
        }
        super.onDestroy()
    }

    override fun navigateTo(fragment: Fragment, addToBackStack: Boolean) {
        val tx = supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
        if (addToBackStack) tx.addToBackStack(null)
        tx.commit()
    }

    override fun navigateAsRoot(fragment: Fragment) {
        supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }

    override fun setStatusBarLight(light: Boolean) {
        binding.statusBarSpacer.setBackgroundColor(
            ContextCompat.getColor(this, if (light) R.color.background else R.color.brand_dark)
        )
        WindowCompat.getInsetsController(window, binding.root).isAppearanceLightStatusBars = light
    }
}
