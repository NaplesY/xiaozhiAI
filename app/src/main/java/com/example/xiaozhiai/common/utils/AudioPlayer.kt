package com.example.xiaozhiai.common.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch



class AudioPlayer(
    private val sampleRate: Int,
    private val channels: Int,
    private val context: Context? = null
) {

    private var isPlaying = false
    private val scope = CoroutineScope(Dispatchers.IO)
    private var playJob : Job? = null
    private var audioTrack: AudioTrack? = null

    private fun getOrCreatePlayer(): AudioTrack {

        val channelConfig = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val bufferSize = AudioTrack.getMinBufferSize(
            sampleRate,
            channelConfig,
            AudioFormat.ENCODING_PCM_16BIT
        ) * 2 // Increase buffer size

        if (audioTrack == null) {
            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelConfig)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }
        return audioTrack!!
    }


    fun start (pcmFlow : Flow<ByteArray>){
        if(isPlaying) return
        isPlaying = true
        audioTrack = getOrCreatePlayer()
        audioTrack?.play()

        playJob = scope.launch{
            pcmFlow.collect { pcmData ->
                if(isPlaying && pcmData != null) {
                    audioTrack?.write(pcmData, 0, pcmData.size)
                }
            }
        }
    }

    fun stop (){
        if(!isPlaying) return
        isPlaying = false
        playJob?.cancel()
        playJob = null
        audioTrack?.stop()
    }

    fun release(){
        stop()
        audioTrack?.release()
        audioTrack = null
        scope.cancel()
    }
}