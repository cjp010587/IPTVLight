package com.example.iptvlight

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("iptv", 0)

    var source by mutableStateOf(prefs.getString("source", "") ?: "")
        private set
    var channels by mutableStateOf<List<Channel>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init {
        if (source.isNotBlank()) {
            // Abre instantaneamente com o cache local; só baixa se não houver cache.
            viewModelScope.launch {
                loading = true
                channels = withContext(Dispatchers.IO) { M3u.parseCache(app) }
                loading = false
                if (channels.isEmpty()) refresh()
            }
        }
    }

    @JvmName("applySource")
    fun setSource(value: String) {
        source = value.trim()
        prefs.edit().putString("source", source).apply()
        refresh()
    }

    fun clear() {
        source = ""
        channels = emptyList()
        error = null
        prefs.edit().remove("source").apply()
    }

    fun refresh() {
        if (source.isBlank()) return
        viewModelScope.launch {
            loading = true
            error = null
            try {
                channels = withContext(Dispatchers.IO) {
                    M3u.fetch(app, source)
                    M3u.parseCache(app).also { if (it.isEmpty()) throw Exception("Nenhum canal encontrado na lista") }
                }
            } catch (e: Exception) {
                error = e.message ?: "Falha ao carregar a lista"
            }
            loading = false
        }
    }
}
