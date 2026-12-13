package br.com.reisdacacheta

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class CachetaAuthSession(
    var accessToken: String,
    var refreshToken: String?,
    val userId: String,
    var onTokensRefreshed: ((CachetaAuthSession) -> Unit)? = null
)

/**
 * Thin Android gateway for Supabase Auth and the authenticated cacheta-api Edge Function.
 * The app contains only the public anon key. The service_role key stays on the server.
 */
object CachetaOnline {
    private val baseUrl get() = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey get() = BuildConfig.SUPABASE_ANON_KEY

    val isConfigured: Boolean
        get() = baseUrl.startsWith("https://") && anonKey.isNotBlank()

    suspend fun signUp(email: String, password: String): CachetaAuthSession? =
        auth("signup", email, password)

    suspend fun signIn(email: String, password: String): CachetaAuthSession =
        auth("token?grant_type=password", email, password)
            ?: throw IllegalStateException("Confirme seu e-mail e entre novamente.")

    private suspend fun auth(path: String, email: String, password: String): CachetaAuthSession? =
        withContext(Dispatchers.IO) {
            requireConfigured()
            val result = request(
                "$baseUrl/auth/v1/$path",
                "POST",
                JSONObject().put("email", email.trim()).put("password", password),
                null
            )
            val token = result.optString("access_token").takeIf { it.isNotBlank() } ?: return@withContext null
            val user = result.optJSONObject("user") ?: throw IllegalStateException("Resposta de autenticação inválida.")
            CachetaAuthSession(token, result.optString("refresh_token").ifBlank { null }, user.getString("id"))
        }

    suspend fun listClubs(session: CachetaAuthSession): JSONObject =
        call(session, JSONObject().put("action", "list_clubs"))

    suspend fun createClub(session: CachetaAuthSession, name: String, description: String = ""): JSONObject =
        call(session, JSONObject().put("action", "create_club").put("name", name).put("description", description))

    suspend fun listTournaments(session: CachetaAuthSession): JSONObject =
        call(session, JSONObject().put("action", "list_tournaments"))

    suspend fun createTournament(session: CachetaAuthSession, title: String, description: String = "", maxPlayers: Int = 16): JSONObject =
        call(session, JSONObject().put("action", "create_tournament").put("title", title)
            .put("description", description).put("maxPlayers", maxPlayers))

    suspend fun joinTournament(session: CachetaAuthSession, tournamentId: String): JSONObject =
        call(session, JSONObject().put("action", "join_tournament").put("tournamentId", tournamentId))

    suspend fun leaderboard(session: CachetaAuthSession): JSONObject =
        call(session, JSONObject().put("action", "leaderboard"))

    suspend fun sendChat(session: CachetaAuthSession, message: String, roomId: String? = null, clubId: String? = null): JSONObject {
        val body = JSONObject().put("action", "send_chat").put("message", message)
        roomId?.let { body.put("roomId", it) }
        clubId?.let { body.put("clubId", it) }
        return call(session, body)
    }

    suspend fun listChat(session: CachetaAuthSession, roomId: String? = null, clubId: String? = null): JSONObject {
        val body = JSONObject().put("action", "list_chat")
        roomId?.let { body.put("roomId", it) }
        clubId?.let { body.put("clubId", it) }
        return call(session, body)
    }

    suspend fun createRoom(session: CachetaAuthSession, title: String, targetPoints: Int): JSONObject =
        call(session, JSONObject().put("action", "create_room").put("title", title).put("targetPoints", targetPoints))

    suspend fun listRooms(session: CachetaAuthSession): JSONObject =
        call(session, JSONObject().put("action", "list_rooms"))

    suspend fun joinRoom(session: CachetaAuthSession, code: String): JSONObject =
        call(session, JSONObject().put("action", "join_room").put("code", code.trim().uppercase()))

    suspend fun roomState(session: CachetaAuthSession, roomId: String): JSONObject =
        call(session, JSONObject().put("action", "room_state").put("roomId", roomId))

    suspend fun setReady(session: CachetaAuthSession, roomId: String, ready: Boolean): JSONObject =
        call(session, JSONObject().put("action", "ready").put("roomId", roomId).put("ready", ready))

    suspend fun startGame(session: CachetaAuthSession, roomId: String): JSONObject =
        call(session, JSONObject().put("action", "start_game").put("roomId", roomId))

    suspend fun myState(session: CachetaAuthSession, roomId: String): JSONObject =
        call(session, JSONObject().put("action", "my_state").put("roomId", roomId))

    suspend fun batTen(session: CachetaAuthSession, roomId: String): JSONObject =
        call(session, JSONObject().put("action", "bat_ten").put("roomId", roomId))

    suspend fun batAcross(session: CachetaAuthSession, roomId: String): JSONObject =
        call(session, JSONObject().put("action", "bat_across").put("roomId", roomId))

    suspend fun nextRound(session: CachetaAuthSession, roomId: String): JSONObject =
        call(session, JSONObject().put("action", "next_round").put("roomId", roomId))

    suspend fun gameAction(
        session: CachetaAuthSession,
        roomId: String,
        action: String,
        cardId: Int = -1
    ): JSONObject = call(
        session,
        JSONObject().put("action", "game_action").put("roomId", roomId)
            .put("gameAction", action).put("cardId", cardId)
    )

    private suspend fun call(session: CachetaAuthSession, body: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            requireConfigured()
            try {
                request("$baseUrl/functions/v1/cacheta-api", "POST", body, session.accessToken)
            } catch (error: IllegalStateException) {
                if (error.message?.contains("(HTTP 401)") != true || !refreshSession(session)) throw error
                request("$baseUrl/functions/v1/cacheta-api", "POST", body, session.accessToken)
            }
        }

    // Supabase rotates refresh tokens. Keep the current pair in the live session and retry once.
    private fun refreshSession(session: CachetaAuthSession): Boolean {
        val refresh = session.refreshToken?.takeIf { it.isNotBlank() } ?: return false
        val result = request(
            "$baseUrl/auth/v1/token?grant_type=refresh_token",
            "POST",
            JSONObject().put("refresh_token", refresh),
            null
        )
        val access = result.optString("access_token").takeIf { it.isNotBlank() } ?: return false
        session.accessToken = access
        session.refreshToken = result.optString("refresh_token").takeIf { it.isNotBlank() } ?: refresh
        session.onTokensRefreshed?.invoke(session)
        return true
    }

    private fun requireConfigured() {
        check(isConfigured) {
            "Servidor online ainda não configurado. É necessário conectar um projeto Supabase."
        }
    }

    private fun request(
        endpoint: String,
        method: String,
        body: JSONObject,
        accessToken: String?
    ): JSONObject {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (accessToken != null) setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()
            val response = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
            if (status !in 200..299) {
                val message = response.optString("msg")
                    .ifBlank { response.optString("message") }
                    .ifBlank { response.optString("error_description") }
                    .ifBlank { response.optString("error") }
                    .ifBlank { "Falha de conexão" } + " (HTTP $status)"
                throw IllegalStateException(message)
            }
            return response
        } finally {
            connection.disconnect()
        }
    }
}
