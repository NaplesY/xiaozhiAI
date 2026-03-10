package com.example.xiaozhiai.common.constant

class AudioConstant {
    companion object{
        const val TAG = "AudioManager"
        const val ENCODE_SAMPLE_RATE = 16000 // 编码采样率
        const val DECODE_SAMPLE_RATE = 24000 // 解码采样率
        const val CHANNEL_CONFIG = android.media.AudioFormat.CHANNEL_IN_MONO // 单声道
        const val AUDIO_FORMAT = android.media.AudioFormat.ENCODING_PCM_16BIT //
        const val FRAME_DURATION_MS = 60 // 每帧持续时间（毫秒）
        const val FRAME_SIZE = (ENCODE_SAMPLE_RATE * FRAME_DURATION_MS) / 1000 * 2 // 16位PCM
    }
}