package com.wakequest.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.wakequest.app.data.model.Alarm
import com.wakequest.app.data.model.PlayerProgress
import com.wakequest.app.data.model.WakeEvent
import com.wakequest.app.data.repo.AlarmRepository
import com.wakequest.app.data.repo.ProgressRepository
import com.wakequest.app.data.repo.SettingsRepository
import com.wakequest.app.ui.social.SocialViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

class AlarmListViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = AlarmRepository(app)

    val alarms: StateFlow<List<Alarm>> = repo.observeAlarms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun toggle(alarm: Alarm, enabled: Boolean) = viewModelScope.launch {
        repo.setEnabled(alarm, enabled)
    }

    fun delete(alarm: Alarm) = viewModelScope.launch {
        repo.deleteAlarm(alarm)
    }
}

class AlarmEditViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = AlarmRepository(app)

    suspend fun load(id: Long): Alarm? = if (id <= 0) null else repo.getAlarm(id)

    fun save(alarm: Alarm, onDone: (Long) -> Unit) = viewModelScope.launch {
        val id = repo.saveAlarm(alarm)
        onDone(id)
    }

    fun delete(alarm: Alarm, onDone: () -> Unit) = viewModelScope.launch {
        repo.deleteAlarm(alarm)
        onDone()
    }
}

class RewardsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ProgressRepository(app)

    val progress: StateFlow<PlayerProgress?> = repo.observeProgress()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        viewModelScope.launch { repo.checkAndApplyStreakBreak() }
    }
}

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SettingsRepository(app)
    val languageTag: StateFlow<String> = repo.languageTag
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val darkMode: StateFlow<Boolean> = repo.darkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    // Nullable so the UI can tell "still loading from DataStore" (null) apart from "loaded,
    // user hasn't been onboarded yet" (false) and avoid flashing onboarding to returning users
    // or skipping it for first-time users.
    val onboarded: StateFlow<Boolean?> = repo.onboarded
        .map { it as Boolean? }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setLanguage(tag: String) = viewModelScope.launch { repo.setLanguage(tag) }
    fun setDarkMode(enabled: Boolean) = viewModelScope.launch { repo.setDarkMode(enabled) }
    fun setOnboarded(done: Boolean) = viewModelScope.launch { repo.setOnboarded(done) }
}

/** Powers the history/stats screen (feature #2): last 30 days of wake events + derived stats. */
class HistoryViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ProgressRepository(app)

    private val sinceEpochDay: Long =
        LocalDate.now(ZoneId.systemDefault()).toEpochDay() - 29

    val events: StateFlow<List<WakeEvent>> = repo.observeEventsSince(sinceEpochDay)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

/** Generic factory so AndroidViewModel subclasses can be created with `viewModel(factory = ...)`. */
class AppViewModelFactory(private val app: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        AlarmListViewModel::class.java -> AlarmListViewModel(app) as T
        AlarmEditViewModel::class.java -> AlarmEditViewModel(app) as T
        RewardsViewModel::class.java -> RewardsViewModel(app) as T
        SettingsViewModel::class.java -> SettingsViewModel(app) as T
        HistoryViewModel::class.java -> HistoryViewModel(app) as T
        SocialViewModel::class.java -> SocialViewModel(app) as T
        else -> throw IllegalArgumentException("Unknown ViewModel: $modelClass")
    }
}
