package com.ramia.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Small REST client; credentials stay encrypted on device and provider secrets stay server-side. */
class RamApi(baseUrl: String, private val vault: SessionTokenStore) {
    private val base = baseUrl.trimEnd('/')
    init { require(base.startsWith("https://", ignoreCase = true)) { "L’API RAM IA doit utiliser HTTPS." } }

    suspend fun register(name: String, username: String, email: String, password: String) = call("POST", "/auth/register", JSONObject().put("name",name).put("username",username).put("email",email).put("password",password), false)
    suspend fun verify(email: String, code: String) = call("POST", "/auth/verify-email", JSONObject().put("email",email).put("code",code), false)
    suspend fun resendVerification(email: String) = call("POST", "/auth/resend-verification", JSONObject().put("email",email), false)
    suspend fun forgotPassword(email: String) = call("POST", "/auth/forgot-password", JSONObject().put("email",email), false)
    suspend fun resetPassword(email: String, code: String, newPassword: String) = call("POST", "/auth/reset-password", JSONObject().put("email",email).put("code",code).put("new_password",newPassword), false)
    suspend fun login(email: String, password: String): JSONObject {
        val tokens = call("POST", "/auth/login", JSONObject().put("email",email).put("password",password), authenticated = false)
        vault.save(tokens.getString("access_token"), tokens.getString("refresh_token"))
        return JSONObject().put("status","connected")
    }
    suspend fun logout() { runCatching { call("POST", "/auth/logout", JSONObject()) }; vault.clear() }
    suspend fun sendMessage(content: String): JSONObject {
        val convos = call("GET", "/conversations")
        val items=convos.optJSONArray("items")
        val id = if (items != null && items.length() > 0) items.getJSONObject(0).getString("id")
            else call("POST", "/conversations", JSONObject().put("title","RAM IA")).getString("id")
        return call("POST", "/conversations/$id/messages", JSONObject().put("content",content))
    }
    suspend fun transcribeSpeech(wav: ByteArray): String = withContext(Dispatchers.IO) {
        fun request(token: String?): Pair<Int, String> {
            val boundary = "----RAMIA-${System.nanoTime()}"
            val connection = (URL(base + "/voice/transcribe").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 12000; readTimeout = 90000; doOutput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                token?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            try {
                connection.outputStream.use { out ->
                    fun part(value: String) = out.write(value.toByteArray(Charsets.UTF_8))
                    part("--$boundary\r\nContent-Disposition: form-data; name=\"audio\"; filename=\"ramia.wav\"\r\nContent-Type: audio/wav\r\n\r\n")
                    out.write(wav)
                    part("\r\n--$boundary--\r\n")
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                return code to (stream?.bufferedReader()?.use { it.readText() }.orEmpty())
            } finally { connection.disconnect() }
        }
        var (code, raw) = request(vault.read()?.first)
        if (code == 401) {
            val tokens = vault.read() ?: throw ApiException(401, "Reconnectez-vous.")
            val (refreshCode, refreshRaw) = requestRefresh(tokens.second)
            if (refreshCode !in 200..299) { vault.clear(); throw ApiException(401, "Session expirée. Reconnectez-vous.") }
            val renewed = JSONObject(refreshRaw.toString(Charsets.UTF_8))
            vault.save(renewed.getString("access_token"), renewed.getString("refresh_token"))
            val retry = request(renewed.getString("access_token")); code = retry.first; raw = retry.second
        }
        val json = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        if (code !in 200..299) throw ApiException(code, json.optString("detail", "La transcription OpenAI a échoué."))
        json.optString("text").trim().takeIf { it.isNotEmpty() } ?: throw ApiException(502, "Aucune parole reconnue.")
    }
    suspend fun synthesizeSpeech(content: String): ByteArray = withContext(Dispatchers.IO) {
        fun request(token: String?): Pair<Int, ByteArray> {
            val connection = (URL(base + "/voice/speech").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 12000; readTimeout = 60000
                doOutput = true
                setRequestProperty("Accept", "audio/mpeg")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                token?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            try {
                connection.outputStream.use { it.write(JSONObject().put("content", content).toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                return code to (stream?.use { it.readBytes() } ?: ByteArray(0))
            } finally { connection.disconnect() }
        }
        var (code, bytes) = request(vault.read()?.first)
        if (code == 401) {
            val tokens = vault.read() ?: throw ApiException(401, "Reconnectez-vous.")
            val (refreshCode, refreshBytes) = requestRefresh(tokens.second)
            if (refreshCode !in 200..299) { vault.clear(); throw ApiException(401, "Session expirée. Reconnectez-vous.") }
            val renewed = JSONObject(refreshBytes.toString(Charsets.UTF_8))
            vault.save(renewed.getString("access_token"), renewed.getString("refresh_token"))
            val retry = request(renewed.getString("access_token"))
            code = retry.first
            bytes = retry.second
        }
        if (code !in 200..299) {
            val error = runCatching { JSONObject(bytes.toString(Charsets.UTF_8)).optString("detail") }.getOrDefault("")
            throw ApiException(code, error.ifBlank { "La voix de RAM n’a pas pu être générée." })
        }
        bytes
    }
    private fun requestRefresh(refresh: String): Pair<Int, ByteArray> {
        val connection = (URL(base + "/auth/refresh").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 12000; readTimeout = 20000; doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(JSONObject().put("refresh_token", refresh).toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            return code to (stream?.use { it.readBytes() } ?: ByteArray(0))
        } finally { connection.disconnect() }
    }
    suspend fun usage() = call("GET", "/usage")
    suspend fun conversations() = call("GET", "/conversations")
    suspend fun memories() = call("GET", "/memories")
    suspend fun addMemory(content: String) = call("POST", "/memories", JSONObject().put("content",content).put("category","note"))
    suspend fun updateMemory(id: String, content: String) = call("PUT", "/memories/$id", JSONObject().put("content",content).put("category","note"))
    suspend fun deleteMemory(id: String) = call("DELETE", "/memories/$id")
    suspend fun tasks() = call("GET", "/agent/tasks")
    suspend fun notifications() = call("GET", "/notifications/inbox")
    suspend fun acknowledgeNotification(id: String) = call("POST", "/notifications/${java.net.URLEncoder.encode(id, "UTF-8")}/ack", JSONObject())
    suspend fun automationAccess() = call("GET", "/automations/access")
    suspend fun automations() = call("GET", "/automations")
    suspend fun automation(id: String) = call("GET", "/automations/${java.net.URLEncoder.encode(id, "UTF-8")}")
    suspend fun createAutomation(value: JSONObject) = call("POST", "/automations", value)
    suspend fun setAutomationStatus(id: String, status: String) = call("PATCH", "/automations/${java.net.URLEncoder.encode(id, "UTF-8")}/status", JSONObject().put("status", status))
    suspend fun deleteAutomation(id: String) = call("DELETE", "/automations/${java.net.URLEncoder.encode(id, "UTF-8")}")
    suspend fun emergencyStopAutomations() = call("POST", "/automations/emergency-stop", JSONObject())
    suspend fun startAutomationRun(id: String) = call("POST", "/automations/${java.net.URLEncoder.encode(id, "UTF-8")}/runs/start", JSONObject())
    suspend fun authorizeAutomationStep(id: String, runId: String, stepIndex: Int) = call("POST", "/automations/${java.net.URLEncoder.encode(id, "UTF-8")}/runs/${java.net.URLEncoder.encode(runId, "UTF-8")}/authorize/$stepIndex", JSONObject())
    suspend fun finishAutomationRun(id: String, runId: String, result: JSONObject) = call("POST", "/automations/${java.net.URLEncoder.encode(id, "UTF-8")}/runs/${java.net.URLEncoder.encode(runId, "UTF-8")}/finish", result)
    suspend fun agentTurn(content: String) = call("POST", "/agent/turn", JSONObject().put("content",content))
    suspend fun browserMission(mission: String) = call("POST", "/agent/browser/mission", JSONObject().put("mission",mission), timeoutMs = 240000)
    suspend fun confirmBrowserAction(sessionId: String, approved: Boolean) = call("POST", "/agent/browser/$sessionId/confirm", JSONObject().put("approved",approved), timeoutMs = 240000)
    suspend fun profile() = call("GET", "/me")
    suspend fun subscription() = call("GET", "/subscription")
    suspend fun subscriptionPaymentOptions() = call("GET", "/subscription/payment-options")
    suspend fun startSubscriptionCheckout(method: String, phone: String, countryCode: String? = null, network: String? = null) = call(
        "POST", "/subscription/checkout", JSONObject().put("method", method).put("phone", phone).apply {
            countryCode?.let { put("country_code", it) }
            network?.let { put("network", it) }
        }
    )
    suspend fun subscriptionPaymentStatus(paymentId: String) = call("GET", "/subscription/payments/$paymentId")
    suspend fun pendingSubscriptionPayment() = call("GET", "/subscription/payments/pending")
    suspend fun retrySubscriptionCheckout(paymentId: String, method: String, phone: String, countryCode: String? = null, network: String? = null) = call(
        "POST", "/subscription/payments/$paymentId/retry", JSONObject().put("method",method).put("phone",phone).apply {
            countryCode?.let { put("country_code",it) }
            network?.let { put("network",it) }
        }
    )
    suspend fun createTask(intent: String, plan: JSONObject, risk: String) = call("POST", "/agent/tasks", JSONObject().put("intent",intent).put("plan",plan).put("risk_level",risk))
    suspend fun confirmTask(id: String, confirmed: Boolean) = call("POST", "/agent/tasks/$id/confirm", JSONObject().put("confirmed",confirmed))
    suspend fun logAction(id: String, action: String, mechanism: String, status: String, detail: String?) = call("POST", "/agent/tasks/$id/logs", JSONObject().put("action_type",action).put("mechanism",mechanism).put("status",status).put("detail",detail))
    suspend fun completeTask(id: String) = call("POST", "/agent/tasks/$id/complete", JSONObject())
    suspend fun analyzeVision(base64: String, mimeType: String, question: String) = call("POST", "/vision/analyze", JSONObject().put("consent",true).put("image_base64",base64).put("mime_type",mimeType).put("question",question))

    private suspend fun call(method: String, path: String, body: JSONObject? = null, authenticated: Boolean = true, timeoutMs: Int = 90000): JSONObject = withContext(Dispatchers.IO) {
        val response = execute(method,path,body,authenticated,timeoutMs)
        if (authenticated && response.first == 401) {
            val tokens = vault.read() ?: throw ApiException(401,"Reconnectez-vous.")
            val refreshResponse = execute("POST","/auth/refresh",JSONObject().put("refresh_token",tokens.second),false)
            if (refreshResponse.first !in 200..299) { vault.clear(); throw ApiException(401,"Session expirée. Reconnectez-vous.") }
            val renewed = JSONObject(refreshResponse.second)
            vault.save(renewed.getString("access_token"),renewed.getString("refresh_token"))
            return@withContext parseResponse(execute(method,path,body,true,timeoutMs))
        }
        parseResponse(response)
    }

    private fun execute(method: String,path: String,body: JSONObject?,authenticated: Boolean,timeoutMs: Int = 90000): Pair<Int,String> {
        val connection = (URL(base+path).openConnection() as HttpURLConnection).apply {
            requestMethod=method; connectTimeout=12000; readTimeout=timeoutMs
            setRequestProperty("Accept","application/json")
            if (body != null) { doOutput=true; setRequestProperty("Content-Type","application/json; charset=utf-8") }
            if (authenticated) vault.read()?.first?.let { setRequestProperty("Authorization","Bearer $it") }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code=connection.responseCode
            val stream=if (code in 200..299) connection.inputStream else connection.errorStream
            val content=stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return code to content
        } finally { connection.disconnect() }
    }
    private fun parseResponse(response: Pair<Int,String>): JSONObject {
        val (code,raw)=response
        val json=runCatching {
            if (raw.trimStart().startsWith("[")) JSONObject().put("items",org.json.JSONArray(raw)) else JSONObject(raw)
        }.getOrElse { JSONObject() }
        if (code !in 200..299) throw ApiException(code,json.optString("detail","Le serveur n’a pas pu traiter la demande."))
        return json
    }
}

class ApiException(val status: Int, message: String): Exception(message)

interface SessionTokenStore {
    fun save(access: String, refresh: String)
    fun read(): Pair<String, String>?
    fun clear()
}
