package com.nhom10.appquanlysanbong.ui.splash

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.ui.auth.openActorHome
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Mở trang chủ phù hợp với phiên trong bộ nhớ. */
class SplashFragment : Fragment(R.layout.fragment_splash) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val owner = viewLifecycleOwner
        owner.lifecycleScope.launch {
            delay(1200)
            owner.lifecycle.withResumed { openActorHome() }
        }
    }
}
