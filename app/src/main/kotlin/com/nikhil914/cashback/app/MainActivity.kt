package com.nikhil914.cashback.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.compose.ui.unit.dp
import com.nikhil914.cashback.app.prefs.UiPrefs
import com.nikhil914.cashback.app.prefs.UiPrefsState
import com.nikhil914.cashback.app.ui.CashbackTheme
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.PrimaryButton
import com.nikhil914.cashback.capture.InboxScanner
import com.nikhil914.cashback.data.repo.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.nikhil914.cashback.app.ai.SmartAssist
import kotlinx.coroutines.Dispatchers

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var scanner: InboxScanner
    @Inject lateinit var uiPrefs: UiPrefs
    @Inject lateinit var smart: SmartAssist

    private var unlocked by mutableStateOf(false)
    private var lastUnlock = 0L
    private var link by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        link = linkFrom(intent)
        setContent {
            val ui by uiPrefs.prefs.collectAsState(initial = UiPrefsState())
            CashbackTheme(mode = ui.theme, reduceMotion = ui.reduceMotion) {
                Surface(Modifier.fillMaxSize(), color = Cb.colors.background) {
                    if (unlocked) {
                        AppRoot(link = link, onLinkHandled = { link = null })
                    } else {
                        Column(
                            Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(getString(R.string.locked), style = CbType.title, color = Cb.colors.textPrimary, modifier = Modifier.padding(bottom = 16.dp))
                            PrimaryButton(getString(R.string.unlock), { authenticate() })
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        linkFrom(intent)?.let { link = it }
    }

    private fun linkFrom(intent: Intent?): Uri? = intent?.data?.takeIf { it.scheme == "cashback" }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            val s = settings.settings.first()
            if (!s.appLock || !canAuthenticate()) {
                unlocked = true
            } else if (!unlocked || System.currentTimeMillis() - lastUnlock > 5 * 60_000) {
                unlocked = false
                authenticate()
            }
            if (s.onboarded) runCatching { scanner.catchUp("APP_OPEN") }
            // Model work only while the app is open: AICore refuses background calls, and it saves battery.
            if (s.onboarded) launch(Dispatchers.IO) { runCatching { smart.onForeground() } }
        }
    }

    override fun onStop() {
        super.onStop()
        if (unlocked) lastUnlock = System.currentTimeMillis()
    }

    private fun authenticators(): Int =
        if (Build.VERSION.SDK_INT in 28..29) BIOMETRIC_WEAK else BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    private fun canAuthenticate(): Boolean =
        BiometricManager.from(this).canAuthenticate(authenticators()) == BiometricManager.BIOMETRIC_SUCCESS

    private fun authenticate() {
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    unlocked = true
                    lastUnlock = System.currentTimeMillis()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.unlock_title))
            .setAllowedAuthenticators(authenticators())
            .apply { if (Build.VERSION.SDK_INT in 28..29) setNegativeButtonText(getString(R.string.cancel)) }
            .build()
        prompt.authenticate(info)
    }
}
