package com.neya.assistant

import android.os.Build
import android.os.Bundle
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Quick settings kholne par phone ka PIN/password maangta hai. */
class AuthActivity : FragmentActivity() {
    companion object {
        @Volatile var graceUntil = 0L
        @Volatile var showing = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showing = true
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    graceUntil = System.currentTimeMillis() + 30000
                    finish()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    Speaker.speak(this@AuthActivity, "wrongpin", "पासवर्ड गलत है।", 3000)
                    NeyaAccessibilityService.instance?.press("home")
                    finish()
                }
            }
        )
        val b = BiometricPrompt.PromptInfo.Builder()
            .setTitle("neya")
            .setSubtitle("Quick settings ke liye phone ka PIN / password daalo")
        if (Build.VERSION.SDK_INT >= 30) {
            b.setAllowedAuthenticators(Authenticators.DEVICE_CREDENTIAL or Authenticators.BIOMETRIC_WEAK)
        } else {
            @Suppress("DEPRECATION")
            b.setDeviceCredentialAllowed(true)
        }
        prompt.authenticate(b.build())
    }

    override fun onDestroy() {
        showing = false
        super.onDestroy()
    }
}
