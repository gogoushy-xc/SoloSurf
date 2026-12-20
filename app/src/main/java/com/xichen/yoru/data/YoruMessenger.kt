package com.xichen.yoru.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object YoruMessenger {
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun show(text: String?) {
        _message.value = text
    }

    fun clear() {
        _message.value = null
    }
}
