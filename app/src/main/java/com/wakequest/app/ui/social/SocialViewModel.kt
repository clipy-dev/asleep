package com.wakequest.app.ui.social

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wakequest.app.data.remote.AsleepApi
import com.wakequest.app.data.remote.AuthRepository
import com.wakequest.app.data.repo.ProgressRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * One ViewModel backing the Social tab: auth, sync, league and friends.
 * The screens all read from the same instance so a login immediately triggers a league pull.
 */
class SocialViewModel(app: Application) : AndroidViewModel(app) {
    private val api = AsleepApi(app)
    private val auth = AuthRepository(app)
    private val progress = ProgressRepository(app)

    val session = auth.session

    enum class AuthMode { LOGIN, REGISTER }

    data class AuthFormState(
        val mode: AuthMode = AuthMode.LOGIN,
        val username: String = "",
        val password: String = "",
        val submitting: Boolean = false,
        val error: String? = null
    )

    private val _form = MutableStateFlow(AuthFormState())
    val form: StateFlow<AuthFormState> = _form.asStateFlow()

    data class LeagueState(
        val entries: List<AsleepApi.LeagueEntry> = emptyList(),
        val yourRank: Int = -1,
        val loading: Boolean = false,
        val error: String? = null
    )

    private val _league = MutableStateFlow(LeagueState())
    val league: StateFlow<LeagueState> = _league.asStateFlow()

    data class FriendsState(
        val friends: List<AsleepApi.FriendEntry> = emptyList(),
        val loading: Boolean = false,
        val lastKickMessage: String? = null,
        val error: String? = null
    )

    private val _friends = MutableStateFlow(FriendsState())
    val friends: StateFlow<FriendsState> = _friends.asStateFlow()

    private val _lastSyncMillis = MutableStateFlow<Long?>(null)
    val lastSyncMillis: StateFlow<Long?> = _lastSyncMillis.asStateFlow()

    val isBackendUnconfigured: Boolean get() = api.isUnconfigured

    fun switchMode(mode: AuthMode) {
        _form.value = _form.value.copy(mode = mode, error = null)
    }

    fun setUsername(u: String) { _form.value = _form.value.copy(username = u, error = null) }
    fun setPassword(p: String) { _form.value = _form.value.copy(password = p, error = null) }

    fun submitAuth() = viewModelScope.launch {
        val state = _form.value
        if (state.username.length < 3 || state.password.length < 6) {
            _form.value = state.copy(error = "min 3-char username, 6-char password")
            return@launch
        }
        _form.value = state.copy(submitting = true, error = null)
        runCatching {
            when (state.mode) {
                AuthMode.LOGIN -> api.login(state.username, state.password)
                AuthMode.REGISTER -> api.register(state.username, state.password)
            }
        }.onSuccess { r ->
            auth.save(r.token, r.username)
            _form.value = AuthFormState() // reset
            syncAndRefresh()
        }.onFailure { t ->
            val msg = t.message ?: "unknown"
            _form.value = state.copy(submitting = false, error = msg)
        }
    }

    fun signOut() {
        auth.clear()
        _league.value = LeagueState()
        _friends.value = FriendsState()
    }

    /** Pushes local progress to the server and pulls the league + friends lists. */
    fun syncAndRefresh() = viewModelScope.launch {
        val s = session.value ?: return@launch
        _league.value = _league.value.copy(loading = true, error = null)
        _friends.value = _friends.value.copy(loading = true, error = null)
        val p = progress.getProgressOrDefault()
        runCatching {
            val serverTime = api.syncProgress(
                token = s.token,
                currentStreak = p.currentStreak,
                bestStreak = p.bestStreak,
                totalXp = p.totalXp,
                gems = p.gems,
                hearts = p.hearts
            )
            _lastSyncMillis.value = serverTime
        }.onFailure { t ->
            _league.value = _league.value.copy(loading = false, error = t.message)
            _friends.value = _friends.value.copy(loading = false, error = t.message)
            return@launch
        }
        runCatching { api.fetchLeague(s.token) }
            .onSuccess { (entries, rank) ->
                _league.value = LeagueState(entries = entries, yourRank = rank, loading = false)
            }
            .onFailure { t -> _league.value = _league.value.copy(loading = false, error = t.message) }
        runCatching { api.fetchFriends(s.token) }
            .onSuccess { f -> _friends.value = FriendsState(friends = f, loading = false) }
            .onFailure { t -> _friends.value = _friends.value.copy(loading = false, error = t.message) }
    }

    fun addFriend(username: String) = viewModelScope.launch {
        val s = session.value ?: return@launch
        runCatching { api.addFriend(s.token, username) }
            .onSuccess { syncAndRefresh() }
            .onFailure { t -> _friends.value = _friends.value.copy(error = t.message) }
    }

    fun kickFriend(username: String) = viewModelScope.launch {
        val s = session.value ?: return@launch
        runCatching { api.kickFriend(s.token, username) }
            .onSuccess { _friends.value = _friends.value.copy(lastKickMessage = "kicked $username") }
            .onFailure { t -> _friends.value = _friends.value.copy(error = t.message) }
    }
}
