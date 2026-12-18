package com.example.data.remote

import com.example.BuildConfig

object SupabaseConfig {
    private const val DEFAULT_PUBLIC_URL = "https://jprngyqpfbcflicxfqxn.supabase.co"

    val url: String
        get() {
            val configured = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
            return if (configured.startsWith("https://") && !configured.contains("YOUR_SUPABASE_URL")) {
                configured
            } else {
                DEFAULT_PUBLIC_URL
            }
        }

    val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val isConfigured: Boolean
        get() = url.startsWith("https://") &&
            anonKey.isNotBlank() &&
            !anonKey.contains("YOUR_SUPABASE_ANON_KEY")

    fun realtimeWebSocketUrl(): String {
        val wssBase = url.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
        return "$wssBase/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
    }
}
