package com.wakequest.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.wakequest.app.data.model.Alarm
import com.wakequest.app.data.model.PlayerProgress
import com.wakequest.app.data.repo.AlarmRepository
import com.wakequest.app.data.repo.ProgressRepository
import com.wakequest.app.data.repo.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    fun setLanguage(tag: String) = viewModelScope.launch { repo.setLanguage(tag) }
    fun setDarkMode(enabled: Boolean) = viewModelScope.launch { repo.setDarkMode(enabled) }
}

/** Generic factory so AndroidViewModel subclasses can be created with `viewModel(factory = ...)`. */
class AppViewModelFactory(private val app: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        AlarmListViewModel::class.java -> AlarmListViewModel(app) as T
        AlarmEditViewModel::class.java -> AlarmEditViewModel(app) as T
        RewardsViewModel::class.java -> RewardsViewModel(app) as T
        SettingsViewModel::class.java -> SettingsViewModel(app) as T
        else -> throw IllegalArgumentException("Unknown ViewModel: $modelClass")
    }
}
