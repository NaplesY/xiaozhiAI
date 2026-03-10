package com.example.xiaozhiai.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.xiaozhiai.audio.AudioEvent
import com.example.xiaozhiai.audio.OpusAudioManager
import com.example.xiaozhiai.common.constant.ViewmodelConstant.Companion.TAG
import com.example.xiaozhiai.data.ConfigManager
import com.example.xiaozhiai.network.OtaService
import com.example.xiaozhiai.pojo.XiaozhiConfig
import com.example.xiaozhiai.network.WebSocketEvent
import com.example.xiaozhiai.network.WebSocketManager
import com.example.xiaozhiai.pojo.MessageDTO
import com.example.xiaozhiai.pojo.MessageRole
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ConversationState {
    IDLE,           // 空闲
    CONNECTING,     // 连接中
    LISTENING,      // 聆听中
    PROCESSING,     // 处理中
    SPEAKING        // 说话中

}

class ConversationViewModel(application: Application) : AndroidViewModel(application) {

    private val gson = Gson()
    private val webSocketManager = WebSocketManager(application)
    private val audioManager = OpusAudioManager()
    private val otaService = OtaService()
    private val configManager = ConfigManager(application)
    private var config = configManager.loadConfig()
    private var recordingJob: Job? = null


    private val _state = MutableStateFlow(ConversationState.IDLE)
    val state : StateFlow<ConversationState> = _state.asStateFlow()

    private val _isConnected = MutableStateFlow<Boolean>(false)
    val isConnected : StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage : StateFlow<String?> = _errorMessage.asStateFlow()

    private val _messages = MutableStateFlow<List<MessageDTO>>(emptyList())
    val messages : StateFlow<List<MessageDTO>> = _messages.asStateFlow()
    // 激活弹窗状态
    private val _showActivationDialog = MutableStateFlow(false)
    val showActivationDialog: StateFlow<Boolean> = _showActivationDialog.asStateFlow()

    private val _activationCode = MutableStateFlow<String?>(null)
    val activationCode: StateFlow<String?> = _activationCode.asStateFlow()

    // 静音状态管理
    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()


    init{
        initializeService()
    }

    /**
     * 发送文本消息
     */
    fun sendTextMessage(text: String) {
        if(_isConnected.value && !text.isBlank()){
            webSocketManager.sendTextMessage(text)
            _state.value = ConversationState.PROCESSING
        } else {
            Log.w(TAG, "无法发送消息，WebSocket未连接或消息为空")
        }
    }

    /**
     * 清除错误消息
     */
    fun clearError() {
    }

    /**
     * 用户确认激活后连接WebSocket
     */
    fun onActivationConfirmed() {
        connectToServer()
        Log.d(TAG, "确认激活")
        _showActivationDialog.value = false
        _activationCode.value = null
    }

    private fun connectToServer() {
        _state.value = ConversationState.CONNECTING

        if(!config.websocketUrl.isBlank()){
            webSocketManager.connect(config.websocketUrl, config.macAddress, config.token)
        } else {
            Log.d(TAG, "WebSocket URL为空，先执行OTA检查获取URL")
            performOtaCheckForWebSocketUrl()
        }

    }

    /**
     * 更新配置并重连
     */
    fun updateConfig(newConfig: XiaozhiConfig) {
        val oldConfig = config
        config = newConfig
        if(oldConfig.websocketUrl != config.websocketUrl ||
            oldConfig.macAddress != config.macAddress||
            oldConfig.token != config.token){
            configManager.saveConfig(config)
            Log.d(TAG, "配置已更新，正在重连...")
        }
        webSocketManager.disconnect()
        connectToServer()
    }
    /**
     * 切换静音状态
     */
    fun toggleMute() {
        _isMuted.value = !_isMuted.value
        Log.d(TAG, "静音状态切换为: ${_isMuted.value}")
        // TODO:如果切换到静音状态，停止当前播放

    }



    private fun initializeService() {
        // 启动事件监听 - 确保在WebSocket连接之前就开始监听
        startEventListening()
        connectToServer()
    }

    /**
     * 启动事件监听
     */
    private fun startEventListening() {
        // 监听WebSocket事件 - 确保在WebSocket连接之前就开始监听
        viewModelScope.launch {
            webSocketManager.events.collect { event ->
                handleWebSocketEvent(event)
            }
        }
        // 监听音频事件
        viewModelScope.launch {
            audioManager.audioEvents.collect { event ->
                handleAudioEvent(event)
            }
        }
    }

    /**
     * 启动语音聆听流程
     */
    fun startAudioListening() {
        if(_state.value == ConversationState.LISTENING) return
        _state.value = ConversationState.LISTENING
        Log.d(TAG, "开始语音聆听，状态已更新为: ${_state.value}")
        audioManager.startRecord()
        webSocketManager.sendStartListeningMessage()

    }
    fun stopAudioListening() {
        if (_state.value != ConversationState.LISTENING) return
        _state.value = ConversationState.PROCESSING
        audioManager.stopRecord()
        Log.d(TAG, "停止语音聆听，状态已更新为: ${_state.value}")
        webSocketManager.sendStopListeningMessage()
    }
    fun cancelAudioListening() {
        if (_state.value != ConversationState.LISTENING) return
        audioManager.stopRecord()
        Log.d(TAG, "取消语音聆听，状态已更新为: ${_state.value}")
        recordingJob?.cancel()
        _state.value = ConversationState.IDLE
    }
    /**
     * 处理WebSocket事件
     */
    private fun handleWebSocketEvent(event: WebSocketEvent){
        when(event){
            WebSocketEvent.HelloReceived -> {
                Log.d(TAG, "收到Hello消息，连接已准备就绪")

            }
            WebSocketEvent.Connected -> {
                _isConnected.value = true
                _state.value = ConversationState.IDLE
                Log.d(TAG, "WebSocket连接成功")
            }
            WebSocketEvent.Disconnected -> {
                _isConnected.value = false
                _state.value = ConversationState.IDLE
                Log.d(TAG, "WebSocket连接已断开")
            }
            is WebSocketEvent.Error -> {
                _state.value = ConversationState.IDLE
                _errorMessage.value = event.error
                Log.e(TAG, "WebSocket发生错误: ${event.error}")
            }
            is WebSocketEvent.BinaryMessage -> {
                handleBinaryMessage(event.data)
            }
            is WebSocketEvent.MCPMessage -> {
                handleMCPMessage(event.message)
            }
            is WebSocketEvent.TextMessage -> {
                handleTextMessage(event.message)
            }
        }
    }
    private fun handleTextMessage(message: JsonObject){
        val type = message.get("type")?.asString
        Log.d(TAG, "收到文本消息,类型: $type")
        val sessionId = message.get("session_id")?.asString
        when(type){
            "stt" -> {

                val text = message.get("text")?.asString
                _messages.value += MessageDTO(
                                    role = MessageRole.USER,
                                    content = text ?: ""
                                )

            }
            "llm" -> {
                // 大模型结果
                val emotion = message.get("emotion")?.asString
                val text = message.get("text")?.asString
            }
            "tts" ->{
                val state = message.get("state")?.asString
                when(state){
                    "start" -> {
                        _state.value = ConversationState.SPEAKING
                        Log.d(TAG, "TTS开始，状态: $state")
                    }
                    "stop" -> {}
                    "sentence_start" -> {
                        val text = message.get("text")?.asString
                        if(!text.isNullOrBlank()) {
                            _messages.value = _messages.value + MessageDTO(
                                role = MessageRole.ASSISTANT,
                                content = text
                            )
                        }
                    }
                }
            }
        }
    }
    /**
     * 处理二进制消息（音频数据）
     */
    private fun handleBinaryMessage(data: ByteArray){
        if(isMuted.value) return
        audioManager.startPlay(data)
        Log.d(TAG, "处理二进制消息，开始播放音频数据")
    }

    private fun handleAudioEvent(event : AudioEvent){
        when(event){
            is AudioEvent.AudioData -> {
                Log.d(TAG, "收到音频数据: ${event.data.size} 字节")
                // 可以在这里处理音频数据，比如发送到服务器
                webSocketManager.sendBinaryMessage(event.data)
            }
            is AudioEvent.Error -> {
                Log.e(TAG, "音频错误: ${event.message}")
                stopAudioListening()
            }
        }
    }

    /**
     * 专门用于获取WebSocket URL的OTA检查
     */
    private fun performOtaCheckForWebSocketUrl() {
        viewModelScope.launch {
            try {
                // 检查OTA URL是否配置
                if (config.otaUrl.isBlank()) {
                    Log.w(TAG, "OTA URL未配置，无法获取WebSocket URL")
                    _errorMessage.value = "OTA URL未配置，无法连接服务器"
                    _state.value = ConversationState.IDLE
                    return@launch
                }

                Log.d(TAG, "执行OTA检查以获取WebSocket URL...")
                val result = otaService.reportDeviceAndGetOta(
                    clientId = config.uuid,
                    deviceId = config.macAddress,
                    otaUrl = config.otaUrl
                )

                result.onSuccess { otaResponse ->
                    Log.d(TAG, "获取WebSocket URL成功: ${otaResponse.websocket.url}")

                    // 更新WebSocket URL
                    if (!otaResponse.websocket.url.isEmpty()) {
                        val newConfig = config.copy(websocketUrl = otaResponse.websocket.url)
                        updateConfig(newConfig)
                        Log.d(TAG, "WebSocket URL已更新并保存到配置")
                    } else {
                        Log.w(TAG, "OTA响应中的WebSocket URL为空，使用现有配置中的URL")
                    }

                    // 处理激活信息（如果是首次激活）
                    otaResponse.activation?.let { activation ->
                        Log.d(TAG, "设备激活信息: ${activation.message}")
                        Log.d(TAG, "激活码: ${activation.code}")
                        // 设备未激活，显示激活弹窗
                        _activationCode.value = activation.code
                        _showActivationDialog.value = true
                        return@onSuccess // 不连接WebSocket，等待用户确认激活
                    }

                    // 使用获取到的WebSocket URL连接（仅在没有activation时）
                    webSocketManager.connect(
                        url = otaResponse.websocket.url,
                        deviceId = config.macAddress,
                        token = config.token
                    )
                }.onFailure { exception ->
                    Log.e(TAG, "获取WebSocket URL失败", exception)
                    _errorMessage.value = "获取WebSocket URL失败: ${exception.message}"
                    _state.value = ConversationState.IDLE
                }
            } catch (e: Exception) {
                Log.e(TAG, "获取WebSocket URL异常", e)
                _errorMessage.value = "获取WebSocket URL异常: ${e.message}"
                _state.value = ConversationState.IDLE
            }
        }
    }



    private fun handleMCPMessage(message: String){}

    override fun onCleared() {
        super.onCleared()
        webSocketManager.cleanup()
        audioManager.cleanup()
    }
}