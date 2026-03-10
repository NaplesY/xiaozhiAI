package com.example.xiaozhiai.network

import android.content.Context
import android.util.Log
import com.example.xiaozhiai.common.constant.WebsocketConstant
import com.example.xiaozhiai.common.constant.WebsocketConstant.Companion.TAG
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.util.concurrent.TimeUnit

sealed class WebSocketEvent{
    object Connected : WebSocketEvent()
    object Disconnected : WebSocketEvent()
    object HelloReceived : WebSocketEvent()
    data class TextMessage(val message: JsonObject) : WebSocketEvent()
    data class BinaryMessage(val data: ByteArray) : WebSocketEvent()
    data class Error(val error: String) : WebSocketEvent()
    data class MCPMessage(val message: String) : WebSocketEvent()
}


class WebSocketManager(val context: Context) {

    private val gson = Gson()
    private var webSocket: WebSocket? = null
    private var isConnected = false
    private var isHandshakeComplete = false
    private var shouldReconnect = true
    private var sessionID: String? = null
    private var helloTimeoutJob : Job? = null

    private var lastUrl: String? = null
    private var lastDeviceId: String? = null
    private var lastToken: String? = null

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _events = MutableSharedFlow<WebSocketEvent>(replay = 1)
    val events: SharedFlow<WebSocketEvent> = _events

    private val client = OkHttpClient.Builder()
        .pingInterval(30, TimeUnit.SECONDS)
        .connectTimeout(WebsocketConstant.CONNECT_TIMEOUT, TimeUnit.SECONDS)
        .readTimeout(WebsocketConstant.READ_TIMEOUT, TimeUnit.SECONDS)
        .writeTimeout(WebsocketConstant.WRITE_TIMEOUT, TimeUnit.SECONDS)
        .build()

    fun connect(url: String, deviceId: String, token: String) {
        Log.d(TAG, "正在连接WebSocket...$url")
        lastUrl = url
        lastDeviceId = deviceId
        lastToken = token

        val request = Request.Builder()
            .url(url)
            .addHeader("Device-ID", deviceId)
            .addHeader("Client-Id", deviceId)
            .addHeader("Protocol-Version", "1")
            .addHeader("Authorization", "Bearer $token")
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener(){
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "WebSocket连接成功")
                isConnected = true
                shouldReconnect = true
                scope.launch {
                    // 发送Hello消息
                    sendHelloMessage()
                    // 启动超时检查
                    startHelloTimeout()
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                Log.d(TAG, "收到文本消息: $text")
                scope.launch {
                    val jsonText = handleTextMessage(text)
                    if (jsonText != null){
                        _events.emit(WebSocketEvent.TextMessage(jsonText))
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                Log.d(TAG, "收到二进制消息: ${bytes.hex()}")
                scope.launch {
                    _events.emit(WebSocketEvent.BinaryMessage(bytes.toByteArray()))
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "WebSocket正在关闭: $code, $reason")
                reconnectAfterDisconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "WebSocket已关闭: $code - $reason")
                reconnectAfterDisconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "WebSocket连接失败", t)
                scope.launch{
                    _events.emit(WebSocketEvent.Error("WebSocket连接失败: ${t.message}"))
                }
                reconnectAfterDisconnect()
            }
        })
    }
    /**
     * 断开连接
     */
    fun disconnect(){
        Log.d(TAG, "断开WebSocket连接")
        shouldReconnect = false
        helloTimeoutJob?.cancel()
        webSocket?.close(1000, "Normal Closure")
        webSocket = null
        isConnected = false
        isHandshakeComplete = false
        sessionID = null

        lastUrl = null
        lastDeviceId = null
        lastToken = null
    }


    /**
     * 清理资源
     */
    fun cleanup() {
        disconnect()
        scope.cancel()
    }


    private fun sendMessage(message: String) {
        if(isConnected && webSocket != null){
            try{
                val success = webSocket!!.send(message)
                Log.d(TAG, "发送消息长度: ${message.length} 字符,成功: $success")
            } catch (e: Exception){
                Log.e(TAG, "发送消息失败", e)
            }
        }else{
            Log.w(TAG, "无法发送消息，WebSocket未连接")
        }
    }

    private fun sendHelloMessage() {
        val hello = JsonObject().apply{
            addProperty("type", "hello")
            addProperty("version", 1)
            addProperty("transport", "websocket")
            add("audio_params", JsonObject().apply {
                addProperty("format", "opus")
                addProperty("sample_rate", 16000)
                addProperty("channels", 1)
                addProperty("frame_duration", 60)
            })
        }
        sendMessage(gson.toJson(hello))
    }

    fun sendTextMessage(text: String) {
        val message = JsonObject().apply {
            sessionID?.let {addProperty("session_id", sessionID)}
            addProperty("type", "listen")
            addProperty("state", "detect")
            addProperty("text", text)
            addProperty("source", "text")
        }
        sendMessage(gson.toJson(message))
    }
    fun sendStartListeningMessage(mode: String = "auto"){
        val message = JsonObject().apply {
            sessionID?.let {addProperty("session_id", sessionID)}
            addProperty("type", "listen")
            addProperty("state", "start")
            addProperty("mode", mode)
        }
        Log.d(TAG, "发送开始监听消息")
        sendMessage(gson.toJson(message))
    }
    fun sendStopListeningMessage(){
        val message = JsonObject().apply {
            sessionID?.let {addProperty("session_id", sessionID)}
            addProperty("type", "listen")
            addProperty("state", "stop")
        }
        Log.d(TAG, "发送停止监听消息")
        sendMessage(gson.toJson(message))
    }

    fun sendBinaryMessage(data: ByteArray) {
        if (isConnected && webSocket != null) {
            try {
                webSocket!!.send(data.toByteString())
                Log.d(TAG, "发送二进制消息: ${data.size} bytes")
            } catch (e: Exception) {
                Log.e(TAG, "发送二进制消息失败", e)
            }
        }
    }


    private fun startHelloTimeout() {
        helloTimeoutJob = scope.launch {
            delay(WebsocketConstant.HELLO_TIMEOUT)
            if (!isHandshakeComplete) {
                Log.e(TAG, "Hello握手超时")
                _events.emit(WebSocketEvent.Error("握手超时"))
                disconnect()
            }
        }
    }

    private fun handleTextMessage(text: String) : JsonObject? {
        val json = gson.fromJson(text, JsonObject::class.java)
        val type = json.get("type")?.asString
        when (type) {
            "hello" ->{
                handleHelloMessage(json)
            }
        }
        return json
    }

    private fun handleHelloMessage(json: JsonObject){
        val transport = json.get("transport")?.asString
        if(transport == "websocket"){
            Log.d(TAG, "握手成功，WebSocket连接已准备就绪")
            sessionID = json.get("session_id")?.asString ?: ""
            isHandshakeComplete = true
            helloTimeoutJob?.cancel()
            scope.launch {
                _events.emit(WebSocketEvent.HelloReceived)
                _events.emit(WebSocketEvent.Connected)
            }
        } else {
            Log.e(TAG, "不支持的传输方式: $transport")
            scope.launch {
                _events.emit(WebSocketEvent.Error("不支持的传输方式: $transport"))
            }
        }
    }

    private fun reconnectAfterDisconnect(){
        Log.d(TAG,"正在尝试重连，$shouldReconnect,$lastUrl,$lastDeviceId,$lastToken ")
        isConnected = false
        isHandshakeComplete = false
        sessionID = null
        scope.launch {
            delay(WebsocketConstant.RECONNECT_DELAY)
            if(shouldReconnect && lastUrl != null && lastDeviceId != null && lastToken != null){
                Log.d(TAG,"重连条件满足，正在重连...")
                connect(lastUrl!!, lastDeviceId!!, lastToken!!)
            }
        }
    }
}