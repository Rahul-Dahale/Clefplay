package com.clefplay.core

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit

/** Talks to Supabase over plain HTTPS: sign-in, database tables, and file storage. */
object Api {
    val http: OkHttpClient = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(10, TimeUnit.MINUTES).build()
    @Volatile var session: Session? = null
    var onSession: (Session?) -> Unit = {}
    private val JSON_TYPE = "application/json".toMediaType()

    private fun req(url: String, auth: Boolean = true): Request.Builder {
        val token = if (auth) (session?.access ?: Config.ANON_KEY) else Config.ANON_KEY
        return Request.Builder().url(url).header("apikey", Config.ANON_KEY).header("Authorization", "Bearer $token")
    }

    private fun message(code: Int, body: String): String = try {
        val o = JSONObject(body)
        listOf("error_description", "msg", "message", "error").firstNotNullOfOrNull { k -> o.optString(k).takeIf { it.isNotBlank() } } ?: "Error $code"
    } catch (e: Exception) { if (body.isNotBlank() && body.length < 200) body else "Error $code" }

    private fun exec(make: () -> Request): String {
        var res = http.newCall(make()).execute()
        var body = res.body?.string().orEmpty()
        if ((res.code == 401 || (res.code == 400 && body.contains("JWT"))) && session != null && refreshToken()) {
            res = http.newCall(make()).execute(); body = res.body?.string().orEmpty()
        }
        if (!res.isSuccessful) throw ApiException(message(res.code, body))
        return body
    }

    // ---------------- sign-in ----------------
    private fun parseSession(o: JSONObject): Session? {
        val at = o.optString("access_token"); if (at.isBlank()) return null
        val u = o.optJSONObject("user")
        return Session(at, o.optString("refresh_token"), u?.optString("id").orEmpty(), u?.optString("email").orEmpty())
    }

    fun signIn(email: String, password: String): Session {
        val body = JSONObject().put("email", email).put("password", password).toString().toRequestBody(JSON_TYPE)
        val text = exec { req("${Config.SUPABASE_URL}/auth/v1/token?grant_type=password", false).post(body).build() }
        return parseSession(JSONObject(text)) ?: throw ApiException("Could not sign in")
    }

    /** Returns null when the project requires the email to be confirmed first. */
    fun signUp(email: String, password: String, name: String): Session? {
        val body = JSONObject().put("email", email).put("password", password).put("data", JSONObject().put("name", name)).toString().toRequestBody(JSON_TYPE)
        val text = exec { req("${Config.SUPABASE_URL}/auth/v1/signup", false).post(body).build() }
        return parseSession(JSONObject(text))
    }

    fun recover(email: String) {
        val body = JSONObject().put("email", email).toString().toRequestBody(JSON_TYPE)
        exec { req("${Config.SUPABASE_URL}/auth/v1/recover", false).post(body).build() }
    }

    @Synchronized fun refreshToken(): Boolean {
        val s = session ?: return false
        if (s.refresh.isBlank()) return false
        return try {
            val body = JSONObject().put("refresh_token", s.refresh).toString().toRequestBody(JSON_TYPE)
            val res = http.newCall(req("${Config.SUPABASE_URL}/auth/v1/token?grant_type=refresh_token", false).post(body).build()).execute()
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) { if (res.code in 400..403) { session = null; onSession(null) }; false }
            else { val n = parseSession(JSONObject(text)); if (n != null) { session = n; onSession(n); true } else false }
        } catch (e: Exception) { false }
    }

    fun logout() {
        try { exec { req("${Config.SUPABASE_URL}/auth/v1/logout").post("".toRequestBody(JSON_TYPE)).build() } } catch (_: Exception) {}
    }

    // ---------------- email confirmation, QR sign-in, server functions ----------------
    /** Exchanges the one-time token from a pairing (or an email link) for a session. */
    fun verifyOtp(tokenHash: String): Session {
        val body = JSONObject().put("type", "magiclink").put("token_hash", tokenHash).toString().toRequestBody(JSON_TYPE)
        val text = exec { req("${Config.SUPABASE_URL}/auth/v1/verify", false).post(body).build() }
        return parseSession(JSONObject(text)) ?: throw ApiException("Could not sign in")
    }

    /** Sends the confirmation email again. */
    fun resendConfirmation(email: String) {
        val body = JSONObject().put("type", "signup").put("email", email).toString().toRequestBody(JSON_TYPE)
        exec { req("${Config.SUPABASE_URL}/auth/v1/resend", false).post(body).build() }
    }

    /** Builds a session from the tokens in a clefplay://auth link. The user id and email come from the access token. */
    fun sessionFromTokens(access: String, refresh: String): Session {
        val part = access.split(".").getOrNull(1) ?: throw ApiException("Invalid link")
        val json = String(android.util.Base64.decode(part, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP), Charsets.UTF_8)
        val o = JSONObject(json)
        return Session(access, refresh, o.getString("sub"), o.optString("email"))
    }

    /** Calls a server function (backend/supabase/functions) as the signed-in user. */
    fun function(name: String, json: String): String = exec { req("${Config.SUPABASE_URL}/functions/v1/$name").post(json.toRequestBody(JSON_TYPE)).build() }

    /** Calls a database function that the app may use without signing in (see schema.sql, section 7). */
    fun rpc(name: String, json: String): String = exec { req("${Config.SUPABASE_URL}/rest/v1/rpc/$name", false).post(json.toRequestBody(JSON_TYPE)).build() }

    // ---------------- database ----------------
    fun get(path: String): JSONArray = JSONArray(exec { req("${Config.SUPABASE_URL}/rest/v1/$path").get().build() })

    fun send(method: String, path: String, json: String? = null, prefer: String? = null): String {
        val body = (json ?: "").toRequestBody(JSON_TYPE)
        return exec {
            val b = req("${Config.SUPABASE_URL}/rest/v1/$path").header("Content-Type", "application/json")
            if (prefer != null) b.header("Prefer", prefer)
            b.method(method, if (method == "DELETE" && json == null) null else body).build()
        }
    }

    // ---------------- file storage ----------------
    fun publicUrl(bucket: String, path: String) = "${Config.SUPABASE_URL}/storage/v1/object/public/$bucket/$path"

    fun upload(bucket: String, path: String, mime: String, length: Long, open: () -> InputStream, progress: (Float) -> Unit): String {
        val type = runCatching { mime.toMediaType() }.getOrNull() ?: "application/octet-stream".toMediaType()
        exec {
            val body = object : RequestBody() {
                override fun contentType() = type
                override fun contentLength() = length
                override fun writeTo(sink: BufferedSink) {
                    open().use { input ->
                        val buf = ByteArray(64 * 1024); var sent = 0L
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            sink.write(buf, 0, n); sent += n
                            if (length > 0) progress(sent.toFloat() / length)
                        }
                    }
                }
            }
            req("${Config.SUPABASE_URL}/storage/v1/object/$bucket/$path").header("x-upsert", "true").post(body).build()
        }
        return publicUrl(bucket, path)
    }

    fun deleteObject(bucket: String, path: String) {
        exec { req("${Config.SUPABASE_URL}/storage/v1/object/$bucket/$path").delete().build() }
    }

    /** Saves a file to disk with progress. Used for offline downloads. */
    fun download(url: String, dest: File, progress: (Float) -> Unit) {
        http.newCall(Request.Builder().url(url).build()).execute().use { res ->
            if (!res.isSuccessful) throw ApiException("Download failed (${res.code})")
            val body = res.body ?: throw ApiException("Empty download")
            val total = body.contentLength(); var done = 0L
            body.byteStream().use { input -> dest.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n); done += n
                    if (total > 0) progress(done.toFloat() / total)
                }
            } }
        }
    }
}
