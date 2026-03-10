package com.example.xiaozhiai.data

import android.content.Context
import android.content.SharedPreferences
import com.example.xiaozhiai.common.constant.ConfigConstant.Companion.KEY_CONFIG
import com.example.xiaozhiai.common.constant.ConfigConstant.Companion.PREFS_NAME
import com.example.xiaozhiai.pojo.XiaozhiConfig
import com.example.xiaozhiai.ui.theme.XiaozhiaiTheme
import com.google.gson.Gson

class ConfigManager(private val context : Context) {
    private val sharedPreferences: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadConfig(): XiaozhiConfig {
        val configJson = sharedPreferences.getString(KEY_CONFIG, null)
        return if (configJson != null) {
            gson.fromJson(configJson, XiaozhiConfig::class.java)
        } else {
            XiaozhiConfig.createDefault()
        }
    }

    fun saveConfig(config: XiaozhiConfig) {
        val configJson = gson.toJson(config)
        sharedPreferences.edit()
            .putString(KEY_CONFIG, configJson)
            .apply()
    }

    fun isConfigComplete(config: XiaozhiConfig): Boolean {
        return config.name.isNotBlank() &&
               (config.otaUrl.isNotBlank() || config.websocketUrl.isNotBlank()) &&
               config.macAddress.isNotBlank() &&
               config.token.isNotBlank()
    }

}