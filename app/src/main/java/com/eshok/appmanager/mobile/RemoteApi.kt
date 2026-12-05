package com.eshok.appmanager.mobile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

class RemoteApiException(val status: Int, message: String): Exception(message)
object RemoteApi {
 private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS)
  .readTimeout(18, TimeUnit.SECONDS).callTimeout(22, TimeUnit.SECONDS).build()
 private val jsonType = "application/json; charset=utf-8".toMediaType()
 fun validateUrl(raw: String): String {
  val v = raw.trim().trimEnd('/')
  val u = URI(v)
  require(u.scheme == "https" && !u.host.isNullOrBlank() && u.userInfo == null &&
   u.query == null && u.fragment == null && (u.path.isNullOrEmpty() || u.path == "/")) {
   "Usa la URL HTTPS pública de App Manager (Tailscale Funnel)."
  }
  return v
 }
 suspend fun call(base: String, path: String, method: String = "GET", token: String? = null,
  payload: JSONObject? = null): Any? = withContext(Dispatchers.IO) {
  val builder = Request.Builder().url("${validateUrl(base)}/api/v1/mobile/admin/$path").header("Accept","application/json")
  if (!token.isNullOrBlank()) builder.header("Authorization","Bearer $token")
  when(method) {
   "GET" -> builder.get()
   "DELETE" -> builder.delete((payload?.toString() ?: "").toRequestBody(jsonType))
   else -> builder.method(method,(payload?.toString() ?: "{}").toRequestBody(jsonType))
  }
  http.newCall(builder.build()).execute().use { response ->
   val body = response.body?.string().orEmpty()
   if (!response.isSuccessful) {
    val message = runCatching {
     val detail = JSONObject(body).opt("detail")
     if (detail is JSONObject) detail.optString("message", detail.toString()) else detail?.toString()
    }.getOrNull() ?: "Error HTTP ${response.code}"
    throw RemoteApiException(response.code,message)
   }
   when(body.trim().firstOrNull()) {
    '[' -> JSONArray(body)
    '{' -> JSONObject(body)
    else -> if(body.isBlank()) JSONObject() else body
   }
  }
 }
 suspend fun login(base: String, user: String, pin: String) =
  call(base,"auth/session","POST",payload=JSONObject().put("username",user.trim()).put("pin",pin)) as JSONObject
}
