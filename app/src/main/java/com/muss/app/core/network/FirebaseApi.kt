package com.muss.app.core.network

import com.muss.app.BuildConfig
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.OwnerAuthState
import com.muss.app.core.model.Subscriber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

sealed class LicenseCheckResult {
    data class Ok(val exp: String) : LicenseCheckResult()
    data class Expired(val exp: String) : LicenseCheckResult()
    data object Stopped : LicenseCheckResult()
    data object NetworkError : LicenseCheckResult()
}

class FirebaseException(message: String, val statusCode: Int = 0) : Exception(message)

object FirebaseApi {
    private val apiKey: String get() = BuildConfig.FIREBASE_API_KEY
    private val projectId: String get() = BuildConfig.FIREBASE_PROJECT_ID
    private const val FS_BASE = "https://firestore.googleapis.com"
    private const val ID_BASE = "https://identitytoolkit.googleapis.com"
    private const val TK_BASE = "https://securetoken.googleapis.com"

    suspend fun verifyLicense(hash: String): LicenseCheckResult = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(hash, "UTF-8")
            val url = URL("$FS_BASE/v1/projects/$projectId/databases/(default)/documents/licenses/$encoded?key=$apiKey")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                useCaches = false
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Cache-Control", "no-store")
            }
            val code = conn.responseCode
            if (code == 404) return@withContext LicenseCheckResult.Stopped
            if (code !in 200..299) return@withContext LicenseCheckResult.NetworkError
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val fields = json.optJSONObject("fields") ?: JSONObject()
            val exp = fields.optJSONObject("exp")?.optString("stringValue", "") ?: ""
            val activeObj = fields.optJSONObject("active")
            val isActive = !(activeObj != null && activeObj.has("booleanValue") && !activeObj.optBoolean("booleanValue", true))
            when {
                !isActive -> LicenseCheckResult.Stopped
                exp.isBlank() || exp < Formatters.todayIso() -> LicenseCheckResult.Expired(exp)
                else -> LicenseCheckResult.Ok(exp)
            }
        } catch (_: Exception) {
            LicenseCheckResult.NetworkError
        }
    }

    suspend fun signInOwner(email: String, password: String): OwnerAuthState = withContext(Dispatchers.IO) {
        val url = "$ID_BASE/v1/accounts:signInWithPassword?key=$apiKey"
        val payload = JSONObject().apply {
            put("email", email)
            put("password", password)
            put("returnSecureToken", true)
        }.toString()
        val resp = requestJson(url, "POST", payload, mapOf("Content-Type" to "application/json"))
        val expiresIn = resp.optString("expiresIn", "3600").toLongOrNull() ?: 3600L
        OwnerAuthState(
            email = email,
            refreshToken = resp.optString("refreshToken"),
            idToken = resp.optString("idToken"),
            expMillis = System.currentTimeMillis() + (expiresIn - 60) * 1000L
        )
    }

    suspend fun ensureToken(auth: OwnerAuthState): OwnerAuthState = withContext(Dispatchers.IO) {
        if (auth.idToken.isNotBlank() && System.currentTimeMillis() < auth.expMillis) {
            return@withContext auth
        }
        if (auth.refreshToken.isBlank()) {
            throw FirebaseException("NO_AUTH")
        }
        val url = "$TK_BASE/v1/token?key=$apiKey"
        val body = "grant_type=refresh_token&refresh_token=${URLEncoder.encode(auth.refreshToken, "UTF-8")}"
        val resp = requestJson(url, "POST", body, mapOf("Content-Type" to "application/x-www-form-urlencoded"))
        val expiresIn = resp.optString("expires_in", "3600").toLongOrNull() ?: 3600L
        auth.copy(
            idToken = resp.optString("id_token"),
            refreshToken = resp.optString("refresh_token").ifBlank { auth.refreshToken },
            expMillis = System.currentTimeMillis() + (expiresIn - 60) * 1000L
        )
    }

    suspend fun loadSubscribers(auth: OwnerAuthState): Pair<OwnerAuthState, List<Subscriber>> =
        withContext(Dispatchers.IO) {
            val freshAuth = ensureToken(auth)
            val url = docUrl("subs", "") + "?pageSize=300"
            val json = requestJson(
                url,
                "GET",
                null,
                mapOf(
                    "Authorization" to "Bearer ${freshAuth.idToken}",
                    "Content-Type" to "application/json"
                )
            )
            val docs = json.optJSONArray("documents") ?: JSONArray()
            val list = ArrayList<Subscriber>(docs.length())
            for (i in 0 until docs.length()) {
                list.add(decodeSubscriber(docs.getJSONObject(i)))
            }
            freshAuth to list.sortedByDescending { it.created }
        }

    suspend fun putSubscriber(auth: OwnerAuthState, sub: Subscriber): OwnerAuthState =
        withContext(Dispatchers.IO) {
            val freshAuth = ensureToken(auth)
            val headers = mapOf(
                "Authorization" to "Bearer ${freshAuth.idToken}",
                "Content-Type" to "application/json"
            )
            val subBody = encodeFields(
                mapOf(
                    "name" to sub.name,
                    "phone" to sub.phone,
                    "note" to sub.note,
                    "code" to sub.code,
                    "exp" to sub.exp,
                    "active" to sub.active,
                    "created" to sub.created
                )
            ).toString()
            val licBody = encodeFields(
                mapOf(
                    "exp" to sub.exp,
                    "active" to sub.active
                )
            ).toString()
            requestJson(docUrl("subs", sub.id), "PATCH", subBody, headers)
            requestJson(docUrl("licenses", sub.id), "PATCH", licBody, headers)
            freshAuth
        }

    suspend fun deleteSubscriber(auth: OwnerAuthState, subId: String): OwnerAuthState =
        withContext(Dispatchers.IO) {
            val freshAuth = ensureToken(auth)
            val headers = mapOf(
                "Authorization" to "Bearer ${freshAuth.idToken}",
                "Content-Type" to "application/json"
            )
            requestJson(docUrl("subs", subId), "DELETE", null, headers)
            requestJson(docUrl("licenses", subId), "DELETE", null, headers)
            freshAuth
        }

    private fun docUrl(collection: String, id: String): String {
        val base = "$FS_BASE/v1/projects/$projectId/databases/(default)/documents/$collection"
        return if (id.isBlank()) base else "$base/${URLEncoder.encode(id, "UTF-8")}"
    }

    private fun encodeFields(map: Map<String, Any>): JSONObject {
        val fields = JSONObject()
        map.forEach { (k, v) ->
            val f = JSONObject()
            when (v) {
                is Boolean -> f.put("booleanValue", v)
                is Number -> f.put("integerValue", v.toLong().toString())
                else -> f.put("stringValue", v.toString())
            }
            fields.put(k, f)
        }
        return JSONObject().put("fields", fields)
    }

    private fun decodeSubscriber(doc: JSONObject): Subscriber {
        val fields = doc.optJSONObject("fields") ?: JSONObject()
        fun str(k: String) = fields.optJSONObject(k)?.optString("stringValue", "") ?: ""
        fun bool(k: String, def: Boolean = true): Boolean {
            val obj = fields.optJSONObject(k) ?: return def
            return if (obj.has("booleanValue")) obj.optBoolean("booleanValue", def) else def
        }
        fun num(k: String): Long {
            val obj = fields.optJSONObject(k) ?: return 0L
            return obj.optString("integerValue", "0").toLongOrNull() ?: 0L
        }
        val rawName = doc.optString("name", "")
        val id = URLDecoder.decode(rawName.substringAfterLast("/"), "UTF-8")
        return Subscriber(
            id = id,
            name = str("name"),
            phone = str("phone"),
            note = str("note"),
            code = str("code"),
            exp = str("exp"),
            active = bool("active", true),
            created = num("created")
        )
    }

    private fun requestJson(
        urlStr: String,
        method: String,
        body: String?,
        headers: Map<String, String>
    ): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 12_000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) {
                doOutput = true
            }
        }
        if (body != null) {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        val json = runCatching { if (text.isBlank()) JSONObject() else JSONObject(text) }.getOrDefault(JSONObject())
        if (code !in 200..299) {
            val errObj = json.optJSONObject("error")
            val msg = errObj?.optString("message")?.ifBlank { errObj.optString("status") }
                ?: "HTTP $code"
            throw FirebaseException(msg, code)
        }
        return json
    }
}
