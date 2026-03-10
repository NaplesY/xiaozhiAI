package com.example.xiaozhiai.common.utils

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OpusEncoder(
    sampleRate: Int,
    channels: Int,
    frameSizeMs: Int
) {

    companion object{
        private const val TAG = "OpusEncoder"
        init {
            System.loadLibrary("app")
        }
    }

    private var nativeEncoderHandle: Long = 0L
    private val frameSize: Int = (sampleRate * frameSizeMs) / 1000
    private val maxOpusBufferSize: Int = frameSize * channels * 2

    init {
        nativeEncoderHandle = nativeInitEncoder(sampleRate, channels, 2048) // OPUS_APPLICATION_VOIP
    }

    suspend fun encode(pcmData: ByteArray): ByteArray? {
        return withContext(Dispatchers.IO){
            Log.d(TAG, "Encoding PCM data of size ${pcmData.size} bytes")
            if (pcmData.size != maxOpusBufferSize) {
                Log.e(TAG, "Input buffer size must be $maxOpusBufferSize bytes (got ${pcmData.size})")
                return@withContext null
            }

            val opusBuffer = ByteArray(maxOpusBufferSize)

            val encodedBytesSize = nativeEncodeBytes(
                nativeEncoderHandle,
                pcmData,
                pcmData.size,
                opusBuffer,
                maxOpusBufferSize
            )

            if (encodedBytesSize > 0) {
                if(encodedBytesSize < maxOpusBufferSize){
                    opusBuffer.copyOf(encodedBytesSize)
                } else {
                    opusBuffer
                }
            } else{
                null
            }
        }

    }

    fun release(){
        if(nativeEncoderHandle != 0L) {
            nativeReleaseEncoder(nativeEncoderHandle)
            nativeEncoderHandle = 0L
        }
    }


    private external fun nativeInitEncoder(sampleRate: Int, channels: Int, application: Int): Long
    private external fun nativeEncodeBytes(
        encoderHandle: Long,
        inputBuffer: ByteArray,
        inputSize: Int,
        outputBuffer: ByteArray,
        maxOutputSize: Int
    ): Int

    private external fun nativeReleaseEncoder(encoderHandle: Long): Unit
}