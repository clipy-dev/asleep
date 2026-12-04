package com.wakequest.app.data.remote

import android.content.Context
import android.util.Log
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Low-level HTTP client for the Cloudflare Workers backend (feature #5/#6/#10).
 *
 * Endpoints:
 *   POST /auth/register   { username, password }           -> { token, user }
 *   POST /auth/login      { username, password }           -> { token, user }
 *   POST /sync            (Bearer token) { progress, wake_events, alarms } -> { ok, server_time }
 *   GET  /league/weekly   (Bearer token)                   -> { entries: [{username, streak, xp, rank}], you: {rank} }
 *   GET  /friends         (Bearer token)                   -> { friends: [{username, streak, last_wake}] }
 *   POST /friends/add     (Bearer token) { username }      -> { ok }
 *   POST /friends/kick    (Bearer token) { username }      -> { ok }
 *
 * The base URL is loaded from `asleep_backend_base_url` string resource so you can repoint it
 * at your own deployment (default is the placeholder — the app still runs fully offline when the
 * URL is a placeholder or the server is down; every call surfaces errors to the caller and the
 * UI gracefully degrades).
 */
class AsleepApi(context: Context) {
    private val baseUrl: String = run {
        val resId = context.resources.getIdentifier(
            "asleep_backend_base_url", "string", context.packageName
        )
        val raw = if (resId != 0) context.getString(resId) else ""
        raw.trim().trimEnd('/').ifBlank { DEFAULT_BASE_URL }
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val TAG = "AsleepApi"
        private const val DEFAULT_BASE_URL = "https://asleep.example.vercel.app/api"
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }

    /** `true` when the user hasn't configured a real backend URL — social features stay inactive. */
    val isUnconfigured: Boolean
        get() = baseUrl.contains("example.vercel.app") || baseUrl.contains("example.workers.dev")

    private suspend fun doRequest(req: Request): String {
        return suspendCancellableCoroutine { cont ->
            val call = client.newCall(req)
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    Log.w(TAG, "request failed: ${req.url}", e)
                    if (cont.isActive) cont.resumeWithException(e)
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { r ->
                        val bodyStr = r.body?.string().orEmpty()
                        if (!r.isSuccessful) {
                            if (cont.isActive) cont.resumeWithException(
                                IOException("HTTP ${r.code}: $bodyStr")
                            )
                        } else if (cont.isActive) cont.resume(bodyStr)
                    }
                }
            })
        }
    }

    private fun jsonRequest(path: String, body: JSONObject, token: String? = null): Request {
        val b = Request.Builder()
            .url(baseUrl + path)
            .post(body.toString().toRequestBody(JSON))
        if (token != null) b.header("Authorization", "Bearer $token")
        return b.build()
    }

    private fun getRequest(path: String, token: String? = null): Request {
        val b = Request.Builder().url(baseUrl + path).get()
        if (token != null) b.header("Authorization", "Bearer $token")
        return b.build()
    }

    data class AuthResult(val token: String, val username: String)

    suspend fun register(username: String, password: String): AuthResult {
        val resp = doRequest(jsonRequest("/auth/register", JSONObject().apply {
            put("username", username); put("password", password)
        }))
        val o = JSONObject(resp)
        return AuthResult(o.getString("token"), o.getJSONObject("user").getString("username"))
    }

    suspend fun login(username: String, password: String): AuthResult {
        val resp = doRequest(jsonRequest("/auth/login", JSONObject().apply {
            put("username", username); put("password", password)
        }))
        val o = JSONObject(resp)
        return AuthResult(o.getString("token"), o.getJSONObject("user").getString("username"))
    }

    suspend fun syncProgress(
        token: String,
        currentStreak: Int,
        bestStreak: Int,
        totalXp: Int,
        gems: Int,
        hearts: Int
    ): Long {
        val body = JSONObject().apply {
            put("progress", JSONObject().apply {
                put("current_streak", currentStreak)
                put("best_streak", bestStreak)
                put("total_xp", totalXp)
                put("gems", gems)
                put("hearts", hearts)
            })
        }
        val resp = doRequest(jsonRequest("/sync", body, token))
        return JSONObject(resp).optLong("server_time", System.currentTimeMillis())
    }

    data class LeagueEntry(val username: String, val streak: Int, val xp: Int, val rank: Int, val isYou: Boolean)

    suspend fun fetchLeague(token: String): Pair<List<LeagueEntry>, Int> {
        val resp = doRequest(getRequest("/league/weekly", token))
        val o = JSONObject(resp)
        val arr = o.optJSONArray("entries") ?: JSONArray()
        val list = buildList {
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                add(
                    LeagueEntry(
                        username = e.getString("username"),
                        streak = e.optInt("streak", 0),
                        xp = e.optInt("xp", 0),
                        rank = e.optInt("rank", i + 1),
                        isYou = e.optBoolean("is_you", false)
                    )
                )
            }
        }
        val yourRank = o.optJSONObject("you")?.optInt("rank", -1) ?: -1
        return list to yourRank
    }

    data class FriendEntry(val username: String, val streak: Int, val lastWakeDay: Long)

    suspend fun fetchFriends(token: String): List<FriendEntry> {
        val resp = doRequest(getRequest("/friends", token))
        val arr = JSONObject(resp).optJSONArray("friends") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                add(
                    FriendEntry(
                        username = e.getString("username"),
                        streak = e.optInt("streak", 0),
                        lastWakeDay = e.optLong("last_wake", 0L)
                    )
                )
            }
        }
    }

    suspend fun addFriend(token: String, username: String) {
        doRequest(jsonRequest("/friends/add", JSONObject().apply { put("username", username) }, token))
    }

    suspend fun kickFriend(token: String, username: String) {
        doRequest(jsonRequest("/friends/kick", JSONObject().apply { put("username", username) }, token))
    }
}
