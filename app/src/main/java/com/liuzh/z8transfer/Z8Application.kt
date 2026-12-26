package com.liuzh.z8transfer

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.liuzh.z8transfer.ftp.FtpReceiverService
import com.liuzh.z8transfer.ui.PrivacyConsentStore

open class Z8Application : Application() {
    private lateinit var consentStore: PrivacyConsentStore
    private var initializedController: AppController? = null
    internal val privacyConsent get() = consentStore.accepted
    val privacyAccepted: Boolean get() = privacyConsent.value
    internal val privacyDeclined: Boolean get() = consentStore.declined
    internal val hasInitializedController: Boolean get() = initializedController != null

    val controller: AppController
        get() {
            check(privacyAccepted) { "相机功能需要先同意隐私说明" }
            return initializedController ?: AppController(this).also { initialized ->
                initializedController = initialized
                ContextCompat.registerReceiver(this, object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        if (!privacyAccepted) return
                        IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                            ?.let(initialized::onDetached)
                    }
                }, IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED), ContextCompat.RECEIVER_NOT_EXPORTED)
            }
        }

    override fun onCreate() {
        super.onCreate()
        consentStore = PrivacyConsentStore(this)
    }

    fun acceptPrivacy(): Boolean = consentStore.accept()
    internal fun declinePrivacy(): Boolean = !privacyAccepted && consentStore.decline()

    // Do not delete existing data. Require idle, disconnected sessions before disabling use.
    internal fun withdrawPrivacy(): Boolean {
        val previous = initializedController
        if (previous?.state?.value?.let { it.busy || it.connected } == true || FtpReceiverService.status.value.active)
            return false
        previous?.stopPhotoScoring()
        previous?.pauseAutoConnection()
        previous?.setForeground(false)
        return consentStore.withdraw()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level in TRIM_MEMORY_RUNNING_LOW..TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_BACKGROUND)
            initializedController?.releaseScoringMemory()
    }
}
