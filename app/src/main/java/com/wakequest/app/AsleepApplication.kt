package com.wakequest.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.wakequest.app.data.repo.SettingsRepository

class AsleepApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Re-apply the user's saved language on process start (AppCompatDelegate state doesn't
        // survive a fresh process, only a config change within one).
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            val tag = SettingsRepository(this@AsleepApplication).languageTag.first()
            val locales = if (tag.isBlank()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }
}
