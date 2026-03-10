package com.example.xiaozhiai.pojo

/**
 * 小智配置数据类
 */
data class XiaozhiConfig(
    val id: String,
    val name: String,
    val otaUrl: String,
    val websocketUrl: String = "",
    val macAddress: String,
    val uuid: String,
    val token: String,
    val mcpEnabled: Boolean = false,
    val mcpServers: List<McpServer> = emptyList()
){
    companion object{
        fun createDefault() : XiaozhiConfig {
            return XiaozhiConfig(
                id = "default",
                name = "测试",
                otaUrl = "",
                websocketUrl = "",
                macAddress = "",
                uuid = java.util.UUID.randomUUID().toString(),
                token = "test-token",
                mcpEnabled = false,
                mcpServers = listOf(
                    McpServer("示例MCP服务器", "ws://example.com/mcp", false)
                )
            )
        }
    }
}

/**
 * MCP服务器配置
 */
data class McpServer(
    val name: String,
    val url: String,
    val enabled: Boolean = true
)