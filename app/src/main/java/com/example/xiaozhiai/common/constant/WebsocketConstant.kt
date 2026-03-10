package com.example.xiaozhiai.common.constant

class WebsocketConstant {

    companion object {
        const val TAG = "WebSocketManager"
        const val RECONNECT_DELAY = 2000L // 增加重连延迟
        const val HELLO_TIMEOUT = 15000L // 延长握手超时到15秒
        const val CONNECT_TIMEOUT = 15L // 连接超时15秒
        const val READ_TIMEOUT = 0L // 读取超时设置为0表示不限制
        const val WRITE_TIMEOUT = 15L // 写入超时15秒

    }
}