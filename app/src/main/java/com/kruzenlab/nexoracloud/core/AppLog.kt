package com.kruzenlab.nexoracloud.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Lightweight in-memory diagnostic log formatted in Asia/Jakarta (WIB).
 * Never logs secrets, hashes, passwords, or OTP codes.
 */
object AppLog {
    private val state = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = state

    private fun stamp(): String = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    }.format(Date())

    fun add(level: String, message: String) {
        val line = "[${stamp()} WIB] $level $message"
        state.update { (it + line).takeLast(300) }
    }

    fun info(message: String) = add("INFO", message)
    fun ok(message: String) = add("OK", message)
    fun warn(message: String) = add("WARN", message)
    fun err(message: String) = add("ERR", message)
    fun clear() {
        state.value = emptyList()
    }
}
