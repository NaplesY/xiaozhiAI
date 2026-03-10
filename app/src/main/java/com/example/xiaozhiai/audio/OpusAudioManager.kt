package com.example.xiaozhiai.audio

import android.util.Log
import com.example.xiaozhiai.common.constant.AudioConstant
import com.example.xiaozhiai.common.constant.AudioConstant.Companion.TAG
import com.example.xiaozhiai.common.utils.AudioPlayer
import com.example.xiaozhiai.common.utils.AudioRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch



sealed class AudioEvent {
    data class AudioData(val data: ByteArray) : AudioEvent()
    data class Error(val message: String) : AudioEvent()
}


class OpusAudioManager {




    private var isPlaybackSetup: Boolean = false
    private var isRecording: Boolean = false

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var recordJob : Job? = null

    private val _audioEvents = MutableSharedFlow<AudioEvent>(replay = 0)
    val audioEvents : SharedFlow<AudioEvent> = _audioEvents.asSharedFlow()
    private val _audioPlaybackFlow = MutableSharedFlow<ByteArray>(replay = 0)

    private val audioPlayer = AudioPlayer(AudioConstant.ENCODE_SAMPLE_RATE, 1)
    private val audioRecorder = AudioRecorder()

    fun startPlay(audioData: ByteArray){
        scope.launch {
            if(!isPlaybackSetup){
                setupAudioPlayback()
            }

            _audioPlaybackFlow.emit(audioData)
        }
    }
    private fun setupAudioPlayback(){
        if(isPlaybackSetup) return
        isPlaybackSetup = true
        val pcmFlow = flow{
            _audioPlaybackFlow.collect { opusData ->
                val pcmData = OpusCodec.decode(opusData)
                pcmData?.let{
                    emit(it)
                }
            }
        }
        audioPlayer.start(pcmFlow)
    }

    fun stopPlay(){
        if(!isPlaybackSetup) return
        isPlaybackSetup = false
        audioPlayer.stop()
        Log.d(TAG, "停止播放")
    }

    fun startRecord(){
        if (isRecording) return
        Log.d(TAG, "开始录音")
        isRecording = true
        recordJob = scope.launch{
            audioRecorder.start().collect { pcmData ->
                Log.d(TAG, "录音获取PCM数据，长度: ${pcmData.size}")
                val opusData = OpusCodec.encode(pcmData)
                opusData?.let {
                    Log.d(TAG, "PCM数据编码为Opus格式，长度: ${opusData.size}")
                    _audioEvents.emit(AudioEvent.AudioData(opusData))
                }
            }
        }
    }

    fun stopRecord(){
        if(!isRecording) return
        isRecording = false
        audioRecorder.stop()
        recordJob?.cancel()
        Log.d(TAG, "停止录音")
    }

    fun cleanup(){
        stopPlay()
        stopRecord()
        scope.cancel()
        audioPlayer.release()
        audioRecorder.release()
        OpusCodec.release()
    }


}