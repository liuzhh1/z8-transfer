package com.liuzh.z8transfer.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Store only the decision and the exact revision; policy changes need a fresh decision. */
internal class PrivacyConsentStore(context: Context) {
    private val data = context.applicationContext.getSharedPreferences("privacy_consent", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(runCatching {
        data.getInt(KEY, 0) == POLICY_REVISION
    }.getOrDefault(false))
    val accepted = current.asStateFlow()
    val declined: Boolean get() = runCatching { data.getBoolean(DECLINED, false) }.getOrDefault(false)

    @Suppress("ApplySharedPref", "UseKtx")
    fun accept(): Boolean {
        if (!data.edit().putInt(KEY, POLICY_REVISION).remove(DECLINED).commit()) return false
        current.value = true
        return true
    }

    @Suppress("ApplySharedPref", "UseKtx")
    fun withdraw(): Boolean {
        if (!data.edit().remove(KEY).putBoolean(DECLINED, true).commit()) return false
        current.value = false
        return true
    }

    @Suppress("ApplySharedPref", "UseKtx")
    fun decline() = withdraw()

    companion object {
        const val POLICY_REVISION = 3
        private const val KEY = "accepted_revision"
        private const val DECLINED = "declined"
    }
}
