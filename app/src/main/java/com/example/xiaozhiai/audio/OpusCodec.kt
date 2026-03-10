package com.example.xiaozhiai.audio

import com.example.xiaozhiai.common.constant.AudioConstant
import com.example.xiaozhiai.common.utils.OpusDecoder
import com.example.xiaozhiai.common.utils.OpusEncoder

object OpusCodec {

    private const val TAG = "OpusCodec"

    private var encoder: OpusEncoder? = null
    private var decoder: OpusDecoder? = null

    // 获取或创建 Encoder，避免重复创建
    @Synchronized
    private fun getOrCreateEncoder(): OpusEncoder {
        if (encoder == null) {
            encoder = OpusEncoder(AudioConstant.ENCODE_SAMPLE_RATE, 1, AudioConstant.FRAME_DURATION_MS)
        }
        return encoder!!
    }

    // 获取或创建 Decoder
    @Synchronized
    private fun getOrCreateDecoder(): OpusDecoder {
        if (decoder == null) {
            decoder = OpusDecoder(AudioConstant.DECODE_SAMPLE_RATE, 1, AudioConstant.FRAME_DURATION_MS)
        }
        return decoder!!
    }

    suspend fun encode(pcmData: ByteArray): ByteArray? {

        return getOrCreateEncoder().encode(pcmData)
    }

    suspend fun decode(opusData: ByteArray): ByteArray? {
        return getOrCreateDecoder().decode(opusData)
    }

    fun release() {
        encoder?.release()
        decoder?.release()
        encoder = null
        decoder = null
    }
}