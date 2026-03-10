package com.example.xiaozhiai.common.utils

import com.example.xiaozhiai.common.constant.AudioConstant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OpusDecoder(
    sampleRate: Int,
    channels: Int,
    frameSizeMs: Int
) {

    companion object{
        private const val TAG = "OpusDecoder"
        init {
            System.loadLibrary("app")
        }
    }

    private var nativeDecoderHandle: Long = 0L
    private val frameSize: Int = (sampleRate * frameSizeMs) / 1000
    private val maxPcmBufferSize: Int = frameSize * channels * 2 // 16-bit PCM

    init {
        nativeDecoderHandle = nativeInitDecoder(sampleRate, channels)
    }

    suspend fun decode(opusData: ByteArray): ByteArray? {
        return withContext(Dispatchers.IO){

            val pcmBuffer = ByteArray(maxPcmBufferSize) // 16-bit PCM

            val decodedBytesSize = nativeDecodeBytes(
                nativeDecoderHandle,
                opusData,
                opusData.size,
                pcmBuffer,
                maxPcmBufferSize
            )

            if (decodedBytesSize > 0) {
                if (decodedBytesSize < pcmBuffer.size) {
                    pcmBuffer.copyOf(decodedBytesSize)
                } else{
                    pcmBuffer
                }
            } else {
                null
            }
        }
    }

    fun release() {
        if(nativeDecoderHandle != 0L) {
            nativeReleaseDecoder(nativeDecoderHandle)
            nativeDecoderHandle = 0L
        }
    }

    private external fun nativeInitDecoder(sampleRate: Int, channels: Int): Long
    private external fun nativeDecodeBytes(
        decoderHandle: Long,
        opusData: ByteArray,
        opusDataSize: Int,
        pcmBuffer: ByteArray,
        pcmBufferSize: Int
    ): Int
    private external fun nativeReleaseDecoder(decoderHandle: Long)

}