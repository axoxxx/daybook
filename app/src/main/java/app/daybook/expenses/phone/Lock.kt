package app.daybook.expenses.phone

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity

/** Opens with the phone's own fingerprint, face, PIN, pattern or password. The app stores no code of its own. */
object Lock {
    /** False when the phone has no screen lock, so there is nothing to check against. */
    fun available(context: Context) = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    /** [fallback] is used before Android 10, where the system shows its own unlock screen. */
    fun ask(activity: ComponentActivity, fallback: (Intent) -> Unit, onOpen: () -> Unit) {
        if (!available(activity)) return onOpen()
        if (Build.VERSION.SDK_INT < 29) {
            @Suppress("DEPRECATION")
            val screen = activity.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Open Daybook", "")
            if (screen == null) onOpen() else fallback(screen)
            return
        }
        val prompt = BiometricPrompt.Builder(activity).setTitle("Open Daybook")
        if (Build.VERSION.SDK_INT >= 30) {
            prompt.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION") prompt.setDeviceCredentialAllowed(true)
        }
        prompt.build().authenticate(
            CancellationSignal(), activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onOpen()
            },
        )
    }
}
