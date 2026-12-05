package com.vistahive.calendarpoc

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal

/** Asks the phone owner to prove who they are before Configuration opens. */
fun interface Authenticator {
    /** [onFailure] gets a message to show, or null when the user simply cancelled. */
    fun authenticate(activity: Activity, onSuccess: () -> Unit, onFailure: (String?) -> Unit)
}

object AuthGate {
    /**
     * The real fingerprint/PIN prompt. Only the on-phone UI tests replace this,
     * because automated tests cannot touch the fingerprint sensor.
     */
    @Volatile
    var authenticator: Authenticator = BiometricAuthenticator
}

/** Android's system fingerprint prompt, with the phone's PIN/pattern/password as fallback. */
object BiometricAuthenticator : Authenticator {
    private const val ALLOWED =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    override fun authenticate(activity: Activity, onSuccess: () -> Unit, onFailure: (String?) -> Unit) {
        val availability = activity.getSystemService(BiometricManager::class.java).canAuthenticate(ALLOWED)
        if (availability != BiometricManager.BIOMETRIC_SUCCESS) {
            onFailure("Set up a fingerprint or screen lock on this phone first.")
            return
        }

        val prompt = BiometricPrompt.Builder(activity)
            .setTitle("Unlock settings")
            .setAllowedAuthenticators(ALLOWED)
            .build()

        prompt.authenticate(
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    onFailure(if (cancelled) null else errString.toString())
                }
            }
        )
    }
}
