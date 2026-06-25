package com.example.tunnel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {
    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private const val MAX_LOGS = 200
    private val dateFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun log(message: String) {
        val time = dateFormat.format(Date())
        val logEntry = "[$time] $message"
        val currentLogs = _logs.value.toMutableList()
        currentLogs.add(0, logEntry)
        if (currentLogs.size > MAX_LOGS) {
            currentLogs.removeAt(currentLogs.size - 1)
        }
        _logs.value = currentLogs
    }

    fun clear() {
        _logs.value = emptyList()
    }
}
