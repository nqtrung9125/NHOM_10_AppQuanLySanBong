package com.nhom10.appquanlysanbong.ui.auth

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.nhom10.appquanlysanbong.BuildConfig
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import kotlinx.coroutines.launch

internal fun normalizePhone(input: String): String = input.filterNot { it.isWhitespace() || it == '.' || it == '-' }
internal fun validPhone(phone: String): Boolean = phone.matches(Regex("0[0-9]{9}"))

internal fun Fragment.localAuthPermission(submitButton: Int): ActivityResultLauncher<String> =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) view?.findViewById<View>(submitButton)?.performClick()
        else if (view != null) authMessage(getString(R.string.auth_local_network_permission))
    }

internal fun <T> Fragment.submitAuth(
    button: View,
    progress: View,
    permission: ActivityResultLauncher<String>,
    onFailure: (AuthResult.Failure) -> Unit,
    onSuccess: (AuthResult.Success<T>) -> Unit,
    request: suspend () -> AuthResult<T>
) {
    if (BuildConfig.DEBUG && Build.VERSION.SDK_INT >= 37 &&
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_LOCAL_NETWORK) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        return
    }

    button.isEnabled = false
    progress.isVisible = true
    val owner = viewLifecycleOwner
    owner.lifecycleScope.launch {
        val result = request()
        owner.lifecycle.withResumed {
            button.isEnabled = true
            progress.isVisible = false
            when (result) {
                is AuthResult.Failure -> onFailure(result)
                is AuthResult.Success -> onSuccess(result)
            }
        }
    }
}

internal fun Fragment.authMessage(message: String) {
    Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
}
