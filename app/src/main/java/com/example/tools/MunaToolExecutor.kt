package com.example.tools

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import com.example.BuildConfig
import com.example.utils.ConnectivityObserver
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "MunaToolExecutor"

class MunaToolExecutor(
    private val context: Context,
    private val connectivityObserver: ConnectivityObserver
) {
    private val appContext = context.applicationContext

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    // Simple sliding-window rate limiter for external network/action tools
    private val recentToolTimestamps = ArrayDeque<Long>()
    private val maxCallsPerWindow = 15
    private val rateWindowMs = 60_000L

    fun buildTools(): List<Tool> {
        val declarations = listOf(
            FunctionDeclaration(
                name = "openWebsite",
                description = "Opens a public http or https website in the device's web browser.",
                parameters = mapOf(
                    "url" to Schema.string("The full http or https website URL to open, e.g. https://www.wikipedia.org")
                )
            ),
            FunctionDeclaration(
                name = "getCurrentTime",
                description = "Retrieves the device's current local date, time, day of week, and timezone.",
                parameters = emptyMap()
            ),
            FunctionDeclaration(
                name = "getDeviceInformation",
                description = "Retrieves permitted basic device and Muna AI app status such as device model, Android version, battery level, and internet connectivity.",
                parameters = emptyMap()
            ),
            FunctionDeclaration(
                name = "searchInformation",
                description = "Searches public factual knowledge online for topics, people, places, science, or definitions.",
                parameters = mapOf(
                    "query" to Schema.string("A clear, concise search query string")
                )
            ),
            FunctionDeclaration(
                name = "calculate",
                description = "Evaluates a mathematical expression accurately (supports +, -, *, /, %, ^, parentheses, sqrt, sin, cos, tan, log, ln, abs, pi, e).",
                parameters = mapOf(
                    "expression" to Schema.string("Mathematical expression to evaluate, e.g. (125 * 4) + sqrt(144)")
                )
            ),
            FunctionDeclaration(
                name = "controlMedia",
                description = "Controls active media playback on the device such as music or podcasts.",
                parameters = mapOf(
                    "action" to Schema.enumeration(
                        values = listOf("play", "pause", "toggle", "next", "previous", "stop"),
                        description = "Media playback action to send to the active media session"
                    )
                )
            )
        )
        return listOf(Tool.functionDeclarations(declarations))
    }

    suspend fun execute(call: FunctionCallPart): FunctionResponsePart {
        if (!allowToolCall()) {
            return errorResponse(
                call,
                "Rate limit exceeded. Please wait a moment before running more actions."
            )
        }

        return try {
            when (call.name) {
                "openWebsite" -> handleOpenWebsite(call)
                "getCurrentTime" -> handleGetCurrentTime(call)
                "getDeviceInformation" -> handleGetDeviceInformation(call)
                "searchInformation" -> handleSearchInformation(call)
                "calculate" -> handleCalculate(call)
                "controlMedia" -> handleControlMedia(call)
                else -> errorResponse(call, "Unknown tool: ${call.name}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Tool execution error for ${call.name}", e)
            errorResponse(call, e.message ?: "Unexpected tool failure.")
        }
    }

    @Synchronized
    private fun allowToolCall(): Boolean {
        val now = SystemClock.elapsedRealtime()
        while (recentToolTimestamps.isNotEmpty() && now - recentToolTimestamps.first() > rateWindowMs) {
            recentToolTimestamps.removeFirst()
        }
        if (recentToolTimestamps.size >= maxCallsPerWindow) {
            return false
        }
        recentToolTimestamps.addLast(now)
        return true
    }

    private fun extractStringArg(call: FunctionCallPart, key: String): String? {
        return call.args[key]?.jsonPrimitive?.contentOrNull?.trim()
    }

    private suspend fun handleOpenWebsite(call: FunctionCallPart): FunctionResponsePart {
        val rawUrl = extractStringArg(call, "url")
        if (rawUrl.isNullOrBlank()) {
            return errorResponse(call, "Missing required 'url' argument.")
        }

        val normalized = if (!rawUrl.contains("://")) {
            "https://$rawUrl"
        } else {
            rawUrl
        }

        val parsed = runCatching { Uri.parse(normalized) }.getOrNull()
            ?: return errorResponse(call, "Invalid URL format.")

        val scheme = parsed.scheme?.lowercase(Locale.US)
        if (scheme != "https" && scheme != "http") {
            return errorResponse(
                call,
                "Blocked unsafe URL scheme '$scheme'. Only http and https links are allowed."
            )
        }
        if (parsed.host.isNullOrBlank()) {
            return errorResponse(call, "URL must include a valid domain host.")
        }

        return withContext(Dispatchers.Main) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val resolved = intent.resolveActivity(appContext.packageManager)
                if (resolved == null) {
                    errorResponse(call, "No web browser is available on this device.")
                } else {
                    appContext.startActivity(intent)
                    successResponse(
                        call,
                        mapOf(
                            "openedUrl" to JsonPrimitive(parsed.toString()),
                            "message" to JsonPrimitive("Opened ${parsed.host} in the browser.")
                        )
                    )
                }
            } catch (e: Exception) {
                errorResponse(call, "Failed to open website: ${e.message}")
            }
        }
    }

    private fun handleGetCurrentTime(call: FunctionCallPart): FunctionResponsePart {
        val calendar = Calendar.getInstance()
        val timeZone = TimeZone.getDefault()
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault()).apply { this.timeZone = timeZone }
        val dateFmt = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).apply { this.timeZone = timeZone }
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).apply { this.timeZone = timeZone }

        return successResponse(
            call,
            mapOf(
                "localTime" to JsonPrimitive(timeFmt.format(calendar.time)),
                "localDate" to JsonPrimitive(dateFmt.format(calendar.time)),
                "isoTimestamp" to JsonPrimitive(isoFmt.format(calendar.time)),
                "timezoneId" to JsonPrimitive(timeZone.id),
                "timezoneName" to JsonPrimitive(timeZone.displayName)
            )
        )
    }

    private fun handleGetDeviceInformation(call: FunctionCallPart): FunctionResponsePart {
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        return successResponse(
            call,
            mapOf(
                "manufacturer" to JsonPrimitive(Build.MANUFACTURER),
                "model" to JsonPrimitive(Build.MODEL),
                "androidVersion" to JsonPrimitive(Build.VERSION.RELEASE ?: "Unknown"),
                "sdkInt" to JsonPrimitive(Build.VERSION.SDK_INT),
                "appName" to JsonPrimitive("Muna AI"),
                "appVersion" to JsonPrimitive(BuildConfig.VERSION_NAME),
                "batteryPercent" to JsonPrimitive(batteryPct),
                "isCharging" to JsonPrimitive(isCharging),
                "internetOnline" to JsonPrimitive(connectivityObserver.isCurrentlyOnline())
            )
        )
    }

    private suspend fun handleSearchInformation(call: FunctionCallPart): FunctionResponsePart {
        val query = extractStringArg(call, "query")
        if (query.isNullOrBlank()) {
            return errorResponse(call, "Missing required 'query' argument.")
        }
        if (query.length > 200) {
            return errorResponse(call, "Search query is too long.")
        }
        if (!connectivityObserver.isCurrentlyOnline()) {
            return errorResponse(call, "Device is offline; cannot reach the search service.")
        }

        return withContext(Dispatchers.IO) {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val searchUrl =
                    "https://en.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=3&namespace=0&format=json"
                val searchReq = Request.Builder()
                    .url(searchUrl)
                    .header("User-Agent", "MunaAIAssistant/1.0 (Android)")
                    .build()

                val searchBody = httpClient.newCall(searchReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext errorResponse(
                            call,
                            "Search service returned HTTP ${resp.code}."
                        )
                    }
                    resp.body?.string().orEmpty()
                }

                val arr = JSONArray(searchBody)
                val titles = arr.optJSONArray(1)
                val urls = arr.optJSONArray(3)
                if (titles == null || titles.length() == 0) {
                    return@withContext errorResponse(
                        call,
                        "No reliable encyclopedia results found for '$query'."
                    )
                }

                val topTitle = titles.getString(0)
                val topUrl = urls?.optString(0).orEmpty()
                val summarySlug = URLEncoder.encode(topTitle.replace(' ', '_'), "UTF-8")
                val summaryUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$summarySlug"
                val summaryReq = Request.Builder()
                    .url(summaryUrl)
                    .header("User-Agent", "MunaAIAssistant/1.0 (Android)")
                    .build()

                var extract = ""
                var resolvedTitle = topTitle
                httpClient.newCall(summaryReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        resolvedTitle = json.optString("title", topTitle)
                        extract = json.optString("extract", "")
                    }
                }

                if (extract.isBlank()) {
                    return@withContext errorResponse(
                        call,
                        "Found topic '$resolvedTitle' but no summary text was returned."
                    )
                }

                successResponse(
                    call,
                    mapOf(
                        "title" to JsonPrimitive(resolvedTitle),
                        "summary" to JsonPrimitive(extract.take(900)),
                        "source" to JsonPrimitive("Wikipedia"),
                        "url" to JsonPrimitive(topUrl)
                    )
                )
            } catch (e: Exception) {
                Log.w(TAG, "Search failed for '$query'", e)
                errorResponse(call, "Search request failed: ${e.message ?: "Network error"}")
            }
        }
    }

    private fun handleCalculate(call: FunctionCallPart): FunctionResponsePart {
        val expr = extractStringArg(call, "expression")
        if (expr.isNullOrBlank()) {
            return errorResponse(call, "Missing required 'expression' argument.")
        }
        if (expr.length > 200) {
            return errorResponse(call, "Expression exceeds 200 characters.")
        }

        return try {
            val result = SafeMathEvaluator(expr).evaluate()
            if (result.isNaN() || result.isInfinite()) {
                errorResponse(call, "Result is undefined (NaN or Infinity).")
            } else {
                val formatted = if (result % 1.0 == 0.0 && abs(result) < 1e15) {
                    result.toLong().toString()
                } else {
                    String.format(Locale.US, "%.8f", result).trimEnd('0').trimEnd('.')
                }
                successResponse(
                    call,
                    mapOf(
                        "expression" to JsonPrimitive(expr),
                        "result" to JsonPrimitive(formatted),
                        "numericValue" to JsonPrimitive(result)
                    )
                )
            }
        } catch (e: IllegalArgumentException) {
            errorResponse(call, e.message ?: "Invalid mathematical expression.")
        }
    }

    private fun handleControlMedia(call: FunctionCallPart): FunctionResponsePart {
        val action = extractStringArg(call, "action")?.lowercase(Locale.US)
            ?: return errorResponse(call, "Missing required 'action' argument.")

        val keyCode = when (action) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "toggle" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> return errorResponse(
                call,
                "Unsupported media action '$action'. Allowed: play, pause, toggle, next, previous, stop."
            )
        }

        return try {
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val now = SystemClock.uptimeMillis()
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
            successResponse(
                call,
                mapOf(
                    "action" to JsonPrimitive(action),
                    "message" to JsonPrimitive("Sent media '$action' command to active player.")
                )
            )
        } catch (e: Exception) {
            errorResponse(call, "Unable to control media playback: ${e.message}")
        }
    }

    private fun successResponse(
        call: FunctionCallPart,
        fields: Map<String, JsonPrimitive>
    ): FunctionResponsePart {
        val payload = JsonObject(mapOf("success" to JsonPrimitive(true)) + fields)
        return FunctionResponsePart(name = call.name, response = payload, id = call.id)
    }

    private fun errorResponse(call: FunctionCallPart, error: String): FunctionResponsePart {
        val payload = JsonObject(
            mapOf(
                "success" to JsonPrimitive(false),
                "error" to JsonPrimitive(error)
            )
        )
        return FunctionResponsePart(name = call.name, response = payload, id = call.id)
    }
}

private class SafeMathEvaluator(private val input: String) {
    private var pos = -1
    private var ch = 0

    private fun nextChar() {
        pos++
        ch = if (pos < input.length) input[pos].code else -1
    }

    private fun eat(charToEat: Int): Boolean {
        while (ch == ' '.code || ch == '\t'.code) nextChar()
        if (ch == charToEat) {
            nextChar()
            return true
        }
        return false
    }

    fun evaluate(): Double {
        nextChar()
        val x = parseExpression()
        while (ch == ' '.code || ch == '\t'.code) nextChar()
        if (pos < input.length) {
            throw IllegalArgumentException("Unexpected character '${ch.toChar()}' in expression.")
        }
        return x
    }

    private fun parseExpression(): Double {
        var x = parseTerm()
        while (true) {
            x = when {
                eat('+'.code) -> x + parseTerm()
                eat('-'.code) -> x - parseTerm()
                else -> return x
            }
        }
    }

    private fun parseTerm(): Double {
        var x = parsePower()
        while (true) {
            x = when {
                eat('*'.code) -> x * parsePower()
                eat('/'.code) -> {
                    val divisor = parsePower()
                    if (divisor == 0.0) throw IllegalArgumentException("Division by zero.")
                    x / divisor
                }
                eat('%'.code) -> {
                    val divisor = parsePower()
                    if (divisor == 0.0) throw IllegalArgumentException("Modulo by zero.")
                    x % divisor
                }
                else -> return x
            }
        }
    }

    private fun parsePower(): Double {
        val base = parseFactor()
        return if (eat('^'.code)) base.pow(parsePower()) else base
    }

    private fun parseFactor(): Double {
        if (eat('+'.code)) return parseFactor()
        if (eat('-'.code)) return -parseFactor()

        val x: Double
        val startPos = pos
        if (eat('('.code)) {
            x = parseExpression()
            if (!eat(')'.code)) throw IllegalArgumentException("Missing closing parenthesis.")
        } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
            while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
            val numberStr = input.substring(startPos, pos)
            x = numberStr.toDoubleOrNull()
                ?: throw IllegalArgumentException("Invalid number '$numberStr'.")
        } else if (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code) {
            while (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code) nextChar()
            val name = input.substring(startPos, pos).lowercase(Locale.US)
            if (name == "pi") return PI
            if (name == "e") return Math.E
            val arg = parseFactor()
            x = when (name) {
                "sqrt" -> {
                    if (arg < 0.0) throw IllegalArgumentException("Square root of negative number.")
                    sqrt(arg)
                }
                "sin" -> sin(Math.toRadians(arg))
                "cos" -> cos(Math.toRadians(arg))
                "tan" -> tan(Math.toRadians(arg))
                "log" -> {
                    if (arg <= 0.0) throw IllegalArgumentException("Logarithm argument must be positive.")
                    log10(arg)
                }
                "ln" -> {
                    if (arg <= 0.0) throw IllegalArgumentException("Natural log argument must be positive.")
                    ln(arg)
                }
                "abs" -> abs(arg)
                else -> throw IllegalArgumentException("Unknown function '$name'.")
            }
        } else {
            throw IllegalArgumentException("Unexpected token near position $pos.")
        }
        return x
    }
}
