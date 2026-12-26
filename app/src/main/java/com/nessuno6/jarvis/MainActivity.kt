package com.nessuno6.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nessuno6.jarvis.apps.BesDevicesBridge
import com.nessuno6.jarvis.apps.SystemIntelligenceBridge
import com.nessuno6.jarvis.oneui.OneUiTheme
import com.nessuno6.jarvis.ui.JarvisRoot
import com.nessuno6.jarvis.ui.JarvisViewModel
import java.util.Locale

class MainActivity : FragmentActivity() {

    private val vm: JarvisViewModel by viewModels()
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val siPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        vm.refreshEcosystemStatus()
        vm.showToast(if (granted) "System Intelligence permission granted" else "Permission denied")
    }

    private val besPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            vm.grantBesConsent()
        } else {
            vm.showToast("Better Ecosystem Services permission denied")
        }
    }

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startVoiceListening()
        } else {
            vm.showToast("Microphone permission is needed for voice input")
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            vm.setNowBarLiveEnabled(true)
        } else {
            vm.showToast("Allow notifications to show Jarvis in the Now Bar")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureHighRefreshRate()

        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale.getDefault()
            }
        }

        handleIncomingIntent(intent)

        setContent {
            OneUiTheme {
                val state by vm.state.collectAsStateWithLifecycle()

                // Enforce FLAG_SECURE whenever Ephemeral Private Session OR Screen Privacy is enabled
                LaunchedEffect(state.isEphemeralSession, state.screenPrivacyFlagSecure) {
                    val secure = state.isEphemeralSession || state.screenPrivacyFlagSecure
                    if (secure) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                // Speak replies on-device via Android TextToSpeech when enabled
                LaunchedEffect(state.lastSpokenReply) {
                    val reply = state.lastSpokenReply
                    if (!reply.isNullOrBlank() && ttsReady) {
                        tts?.speak(reply.take(600), TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
                        vm.consumeSpokenReply()
                    }
                }

                // Refresh ecosystem state on resume & re-lock if biometric lock is enabled
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> {
                                vm.refreshEcosystemStatus()
                                if (vm.prefs.biometricLockEnabled && !vm.state.value.isUnlocked) {
                                    promptBiometricUnlock()
                                }
                            }
                            Lifecycle.Event.ON_STOP -> {
                                stopVoiceListening()
                                if (vm.prefs.biometricLockEnabled) {
                                    vm.setUnlocked(false)
                                }
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                JarvisRoot(
                    vm = vm,
                    onRequestSiPermission = {
                        siPermissionLauncher.launch(SystemIntelligenceBridge.PERMISSION_ACCESS_INDEXED_FILES)
                    },
                    onRequestBesConnection = {
                        if (vm.besBridge.requiresSystemRuntimePermission()) {
                            besPermissionLauncher.launch(BesDevicesBridge.PERMISSION_BES_DEVICES)
                        } else {
                            vm.grantBesConsent()
                        }
                    },
                    onToggleVoiceInput = {
                        if (state.isListeningVoice) {
                            stopVoiceListening()
                        } else if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            startVoiceListening()
                        } else {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onToggleNowBarLive = { enable ->
                        if (!enable) {
                            vm.setNowBarLiveEnabled(false)
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            vm.setNowBarLiveEnabled(true)
                        }
                    },
                    onRequestBiometricUnlock = { promptBiometricUnlock() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onDestroy() {
        stopVoiceListening()
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    /** Mandatory One UI 9 120Hz high-refresh-rate setup (review checklist §Typography). */
    private fun configureHighRefreshRate() {
        runCatching {
            val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else null
            val best = disp?.supportedModes?.maxByOrNull { it.refreshRate }
            if (best != null) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = best.modeId
                    preferredRefreshRate = best.refreshRate
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.frameRateBoostOnTouchEnabled = true
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            ACTION_PRIVATE_SESSION -> vm.startNewSession(ephemeral = true)
            ACTION_NEW_CHAT -> vm.startNewSession(ephemeral = false)
            ACTION_VOICE_ASK, Intent.ACTION_ASSIST -> {
                vm.selectTab(0)
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    startVoiceListening()
                }
            }
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
                if (text.isNotBlank()) {
                    vm.selectTab(0)
                    vm.updateDraft(text)
                }
            }
        }
    }

    private fun startVoiceListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            vm.showToast("On-device speech recognition is unavailable")
            return
        }
        stopVoiceListening()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = vm.setVoiceListening(true)
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = vm.updateVoiceRms(rmsdB)
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = vm.setVoiceListening(false)
                override fun onError(error: Int) {
                    vm.setVoiceListening(false)
                    if (error != SpeechRecognizer.ERROR_CLIENT) {
                        vm.showToast("Voice input stopped")
                    }
                }
                override fun onResults(results: Bundle?) {
                    vm.setVoiceListening(false)
                    val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                    if (best.isNotBlank()) {
                        vm.sendMessage(best)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (partial.isNotBlank()) vm.updateDraft(partial)
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            },
        )
        val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        vm.setVoiceListening(true)
        recognizer.startListening(recIntent)
    }

    private fun stopVoiceListening() {
        runCatching { speechRecognizer?.stopListening() }
        runCatching { speechRecognizer?.cancel() }
        vm.setVoiceListening(false)
    }

    private fun promptBiometricUnlock() {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            vm.setUnlocked(true)
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    vm.setUnlocked(true)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    vm.showToast(errString.toString())
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Jarvis")
            .setSubtitle("Verify your identity to access your private assistant")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }

    companion object {
        const val ACTION_VOICE_ASK = "com.nessuno6.jarvis.ACTION_VOICE_ASK"
        const val ACTION_PRIVATE_SESSION = "com.nessuno6.jarvis.ACTION_PRIVATE_SESSION"
        const val ACTION_NEW_CHAT = "com.nessuno6.jarvis.ACTION_NEW_CHAT"
    }
}
