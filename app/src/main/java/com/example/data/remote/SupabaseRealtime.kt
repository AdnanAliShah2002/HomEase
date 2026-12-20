package com.example.data.remote

import android.util.Log
import com.example.data.model.JobMessage
import com.example.data.model.ProviderLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "SupabaseRealtime"

data class PostgresAction<T>(
    val record: T,
    val eventType: String = "UPDATE"
)

class PostgresChangeFilter {
    var table: String = "provider_locations"
    var filter: String = ""
}

class RealtimeChannel(
    val topic: String,
    private val client: OkHttpClient,
    private val supabaseUrl: String,
    private val anonKey: String,
    private val getLatestLocationFallback: suspend (String) -> ProviderLocation?,
    private val getLatestMessagesFallback: (suspend (String) -> List<JobMessage>)? = null,
    private val accessTokenProvider: (() -> String?)? = null
) {
    private var webSocket: WebSocket? = null
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private var heartbeatJob: Job? = null
    private var pollingJob: Job? = null
    private val refCounter = AtomicInteger(1)

    private var activeFilter = PostgresChangeFilter()
    private val _locationFlow = MutableSharedFlow<PostgresAction<ProviderLocation>>(replay = 1, extraBufferCapacity = 64)
    private val _messageFlow = MutableSharedFlow<PostgresAction<JobMessage>>(replay = 1, extraBufferCapacity = 64)
    private val _jsonFlow = MutableSharedFlow<PostgresAction<JSONObject>>(replay = 1, extraBufferCapacity = 64)
    private var lastEmittedLocation: ProviderLocation? = null
    private val emittedMessageIds = mutableSetOf<String>()
    @Volatile var isJoined: Boolean = false
    @Volatile private var isUnsubscribed: Boolean = false
    @Volatile private var reconnectAttempt: Int = 0
    private val pendingBroadcasts = java.util.concurrent.ConcurrentLinkedQueue<String>()
    var onHistoryRequest: ((String) -> Unit)? = null

    @Suppress("UNCHECKED_CAST")
    fun <T> postgresChangeFlow(
        schema: String = "public",
        configure: PostgresChangeFilter.() -> Unit
    ): Flow<PostgresAction<T>> {
        activeFilter.configure()
        val ws = webSocket
        if (ws != null) {
            joinChannel(ws)
        }
        return when (activeFilter.table) {
            "job_messages" -> _messageFlow.asSharedFlow() as Flow<PostgresAction<T>>
            "provider_locations" -> _locationFlow.asSharedFlow() as Flow<PostgresAction<T>>
            else -> _jsonFlow.asSharedFlow() as Flow<PostgresAction<T>>
        }
    }

    fun subscribe() {
        isUnsubscribed = false
        val token = accessTokenProvider?.invoke()?.takeIf { it.isNotBlank() }
        val wsUrl = buildString {
            append(
                supabaseUrl
                    .replace("https://", "wss://")
                    .replace("http://", "ws://")
            )
            append("/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0")
            if (token != null) {
                append("&token=$token")
            }
        }

        val request = Request.Builder()
            .url(wsUrl)
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                Log.d(TAG, "Realtime WebSocket opened for topic: $topic")
                joinChannel(webSocket)
                startHeartbeat(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isJoined = false
                heartbeatJob?.cancel()
                Log.w(TAG, "Realtime WebSocket failure on $topic: ${t.message}")
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isJoined = false
                heartbeatJob?.cancel()
                Log.d(TAG, "Realtime WebSocket closed on $topic: $reason ($code)")
                if (code != 1000) scheduleReconnect()
            }
        })

        // Extract jobId from filter if present (e.g. "job_id=eq.123")
        val filterVal = activeFilter.filter
        val jobId = if (filterVal.contains("job_id=eq.")) {
            filterVal.substringAfter("job_id=eq.").trim()
        } else if (filterVal.contains("id=eq.")) {
            filterVal.substringAfter("id=eq.").trim()
        } else ""

        // Companion polling fallback strictly for message and provider_location streams
        if (jobId.isNotBlank() && (activeFilter.table == "job_messages" || activeFilter.table == "provider_locations")) {
            startPollingFallback(jobId)
        }
    }

    private fun scheduleReconnect() {
        if (isUnsubscribed) return
        val attempt = (++reconnectAttempt).coerceAtMost(5)
        val delayMs = (1500L * (1 shl (attempt - 1))).coerceAtMost(20000L)
        scope.launch {
            delay(delayMs)
            if (!isUnsubscribed && !isJoined) {
                try {
                    webSocket?.cancel()
                } catch (_: Exception) {
                }
                subscribe()
            }
        }
    }

    private fun joinChannel(ws: WebSocket) {
        try {
            val token = accessTokenProvider?.invoke()?.takeIf { it.isNotBlank() }
            // Join using both the named channel topic and the table config to ensure Phoenix multiplexing succeeds
            val channelTopic = if (topic.startsWith("realtime:")) topic else "realtime:$topic"
            val joinPayload = JSONObject().apply {
                put("topic", channelTopic)
                put("event", "phx_join")
                put("payload", JSONObject().apply {
                    if (token != null) {
                        put("access_token", token)
                    }
                    put("config", JSONObject().apply {
                        put("broadcast", JSONObject().apply {
                            put("ack", true)
                            put("self", false)
                        })
                        val changes = org.json.JSONArray().apply {
                            put(JSONObject().apply {
                                put("event", "*")
                                put("schema", "public")
                                put("table", activeFilter.table)
                                if (activeFilter.filter.isNotBlank()) {
                                    put("filter", activeFilter.filter)
                                }
                            })
                        }
                        put("postgres_changes", changes)
                    })
                })
                put("ref", refCounter.getAndIncrement().toString())
            }
            ws.send(joinPayload.toString())

            // Also join the direct table-scoped topic if different from channel topic
            val tableTopic = if (activeFilter.filter.isNotBlank()) {
                "realtime:public:${activeFilter.table}:${activeFilter.filter}"
            } else {
                "realtime:public:${activeFilter.table}"
            }
            if (tableTopic != channelTopic) {
                val tableJoinPayload = JSONObject().apply {
                    put("topic", tableTopic)
                    put("event", "phx_join")
                    put("payload", JSONObject().apply {
                        if (token != null) {
                            put("access_token", token)
                        }
                        put("config", JSONObject().apply {
                            put("broadcast", JSONObject().apply {
                                put("ack", true)
                                put("self", false)
                            })
                            val changes = org.json.JSONArray().apply {
                                put(JSONObject().apply {
                                    put("event", "*")
                                    put("schema", "public")
                                    put("table", activeFilter.table)
                                    if (activeFilter.filter.isNotBlank()) {
                                        put("filter", activeFilter.filter)
                                    }
                                })
                            }
                            put("postgres_changes", changes)
                        })
                    })
                    put("ref", refCounter.getAndIncrement().toString())
                }
                ws.send(tableJoinPayload.toString())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error joining Realtime channel", e)
        }
    }

    fun sendBroadcast(event: String, payload: JSONObject): Boolean {
        val channelTopic = if (topic.startsWith("realtime:")) topic else "realtime:$topic"
        val broadcastPayload = JSONObject().apply {
            put("topic", channelTopic)
            put("event", "broadcast")
            put("payload", JSONObject().apply {
                put("type", "broadcast")
                put("event", event)
                put("payload", payload)
            })
            put("ref", refCounter.getAndIncrement().toString())
        }.toString()

        val ws = webSocket
        return if (ws != null && isJoined) {
            ws.send(broadcastPayload)
        } else {
            pendingBroadcasts.add(broadcastPayload)
            if (ws == null) {
                subscribe()
            }
            true
        }
    }

    private fun startHeartbeat(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(25000L)
                try {
                    val hb = JSONObject().apply {
                        put("topic", "phoenix")
                        put("event", "heartbeat")
                        put("payload", JSONObject())
                        put("ref", refCounter.getAndIncrement().toString())
                    }
                    ws.send(hb.toString())
                } catch (e: Exception) {
                    Log.w(TAG, "Heartbeat failed", e)
                }
            }
        }
    }

    private fun handleIncomingMessage(text: String) {
        try {
            val msg = JSONObject(text)
            val event = msg.optString("event", "")

            if (event == "phx_reply") {
                val replyStatus = msg.optJSONObject("payload")?.optString("status", "")
                if (replyStatus.equals("ok", ignoreCase = true)) {
                    isJoined = true
                    val ws = webSocket
                    if (ws != null) {
                        while (!pendingBroadcasts.isEmpty()) {
                            val b = pendingBroadcasts.poll() ?: break
                            ws.send(b)
                        }
                    }
                } else {
                    isJoined = false
                    Log.w(TAG, "Realtime phx_reply non-ok on $topic: $text")
                }
                return
            }

            if (event == "broadcast") {
                val payload = msg.optJSONObject("payload") ?: return
                val bEvent = payload.optString("event", "")
                val dataObj = payload.optJSONObject("payload") ?: return
                when (bEvent) {
                    "chat_message", "call_signal" -> {
                        val message = JobMessage.fromJson(dataObj)
                        emitMessage(message, "INSERT")
                    }
                    "history_request" -> {
                        val reqJobId = dataObj.optString("job_id", "")
                        if (reqJobId.isNotBlank()) {
                            onHistoryRequest?.invoke(reqJobId)
                        }
                    }
                    "history_response" -> {
                        val msgsArr = dataObj.optJSONArray("messages")
                        if (msgsArr != null) {
                            for (i in 0 until msgsArr.length()) {
                                val message = JobMessage.fromJson(msgsArr.getJSONObject(i))
                                emitMessage(message, "INSERT")
                            }
                        }
                    }
                    "location_update" -> {
                        val location = ProviderLocation.fromJson(dataObj)
                        emitLocation(location, "UPDATE")
                    }
                }
                return
            }

            if (event == "postgres_changes") {
                val payload = msg.optJSONObject("payload") ?: return
                val data = payload.optJSONObject("data") ?: payload
                val recordObj = data.optJSONObject("record")
                    ?: data.optJSONObject("new")
                    ?: payload.optJSONObject("record")
                    ?: data.optJSONObject("old_record")
                    ?: return
                val type = data.optString("type", payload.optString("type", "UPDATE"))

                when (activeFilter.table) {
                    "job_messages" -> {
                        val message = JobMessage.fromJson(recordObj)
                        emitMessage(message, type)
                    }
                    "provider_locations" -> {
                        val location = ProviderLocation.fromJson(recordObj)
                        emitLocation(location, type)
                    }
                    else -> {
                        scope.launch {
                            _jsonFlow.emit(PostgresAction(record = recordObj, eventType = type))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error parsing incoming realtime message: ${e.message}")
        }
    }

    private fun startPollingFallback(jobId: String) {
        pollingJob?.cancel()
        pollingJob = scope.launch {
            if (activeFilter.table == "job_messages") {
                fetchAndEmitMessages(jobId)
                while (isActive) {
                    delay(3000L) // Poll every 3 seconds for messages
                    fetchAndEmitMessages(jobId)
                }
            } else if (activeFilter.table == "provider_locations") {
                fetchAndEmitLocation(jobId)
                while (isActive) {
                    delay(4000L) // Poll every 4 seconds for provider locations
                    fetchAndEmitLocation(jobId)
                }
            }
        }
    }

    private suspend fun fetchAndEmitLocation(jobId: String) {
        try {
            val location = getLatestLocationFallback(jobId)
            if (location != null) {
                if (lastEmittedLocation == null ||
                    lastEmittedLocation?.lat != location.lat ||
                    lastEmittedLocation?.lng != location.lng ||
                    lastEmittedLocation?.heading != location.heading
                ) {
                    emitLocation(location, "UPDATE")
                }
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun fetchAndEmitMessages(jobId: String) {
        try {
            val messages = getLatestMessagesFallback?.invoke(jobId) ?: emptyList()
            for (msg in messages) {
                if (!emittedMessageIds.contains(msg.id)) {
                    emitMessage(msg, "INSERT")
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun emitLocation(location: ProviderLocation, type: String) {
        lastEmittedLocation = location
        scope.launch {
            _locationFlow.emit(PostgresAction(record = location, eventType = type))
        }
    }

    private fun emitMessage(message: JobMessage, type: String) {
        emittedMessageIds.add(message.id)
        scope.launch {
            _messageFlow.emit(PostgresAction(record = message, eventType = type))
        }
    }

    fun unsubscribe() {
        isUnsubscribed = true
        isJoined = false
        heartbeatJob?.cancel()
        pollingJob?.cancel()
        try {
            val topicStr = if (activeFilter.filter.isNotBlank()) {
                "realtime:public:${activeFilter.table}:${activeFilter.filter}"
            } else {
                "realtime:public:${activeFilter.table}"
            }
            val leavePayload = JSONObject().apply {
                put("topic", topicStr)
                put("event", "phx_leave")
                put("payload", JSONObject())
                put("ref", refCounter.getAndIncrement().toString())
            }
            webSocket?.send(leavePayload.toString())
            webSocket?.close(1000, "Unsubscribed")
        } catch (_: Exception) {
        }
        webSocket = null
        onUnsubscribed?.invoke(topic)
    }

    internal var onUnsubscribed: ((String) -> Unit)? = null
}

class RealtimeClient(
    private val client: OkHttpClient,
    private val supabaseUrl: String,
    private val anonKey: String,
    private val getLatestLocationFallback: suspend (String) -> ProviderLocation?,
    private val getLatestMessagesFallback: (suspend (String) -> List<JobMessage>)? = null,
    private val accessTokenProvider: (() -> String?)? = null
) {
    private val channels = java.util.concurrent.ConcurrentHashMap<String, RealtimeChannel>()

    fun channel(topic: String): RealtimeChannel {
        return channels.computeIfAbsent(topic) {
            RealtimeChannel(
                topic = topic,
                client = client,
                supabaseUrl = supabaseUrl,
                anonKey = anonKey,
                getLatestLocationFallback = getLatestLocationFallback,
                getLatestMessagesFallback = getLatestMessagesFallback,
                accessTokenProvider = accessTokenProvider
            ).apply {
                onUnsubscribed = { t -> channels.remove(t) }
            }
        }
    }
}

