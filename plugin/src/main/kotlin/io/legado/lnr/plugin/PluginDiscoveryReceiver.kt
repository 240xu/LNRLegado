package io.legado.lnr.plugin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 插件发现广播接收器。
 * LNR 通过此 Receiver 发现并加载插件。
 */
class PluginDiscoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {}
}
