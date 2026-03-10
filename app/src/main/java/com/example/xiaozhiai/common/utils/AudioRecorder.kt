package com.example.xiaozhiai.common.utils

import android.Manifest
import android.annotation.SuppressLint
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.annotation.RequiresPermission
import com.example.xiaozhiai.common.constant.AudioConstant
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AudioRecorder{

    companion object{
        private const val TAG = "AudioRecorder"
    }

    private var isRecording = false
    private var audioRecord : AudioRecord? = null



    @SuppressLint("MissingPermission")
    fun start(): Flow<ByteArray> = flow {
        if (isRecording) return@flow
        audioRecord = getOrCreateRecord()
        audioRecord?.startRecording()
        isRecording = true
        Log.d(TAG, "开始录音")

        val buffer = ByteArray(AudioConstant.FRAME_SIZE)
        Log.d(TAG, "录音线程已启动,buffer大小: ${buffer.size} 字节")

        try {
            while (isRecording && currentCoroutineContext().isActive) {
                val readResult = audioRecord?.read(buffer, 0, buffer.size) ?: -1
                if (readResult > 0) {
                    val pcmData = buffer.copyOf(readResult)
                    Log.d(TAG, "录音线程读取到数据,大小: ${pcmData.size} 字节")
                    emit(pcmData)
                }
            }
        } finally {
            stop()
        }
    }

    fun stop() {
        if (!isRecording) return
        isRecording = false
        audioRecord?.stop()
        Log.d(TAG, "停止录音")
    }

    fun release() {
        stop()
        audioRecord?.release()
        audioRecord = null
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun getOrCreateRecord(): AudioRecord {
        if(audioRecord == null){
            val minBufferSize = AudioRecord.getMinBufferSize(
                AudioConstant.ENCODE_SAMPLE_RATE,
                AudioConstant.CHANNEL_CONFIG,
                AudioConstant.AUDIO_FORMAT
            )

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                AudioConstant.ENCODE_SAMPLE_RATE,
                AudioConstant.CHANNEL_CONFIG,
                AudioConstant.AUDIO_FORMAT,
                minBufferSize * 2
            )
        }
        return audioRecord!!
    }
}