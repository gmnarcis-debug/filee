package com.filee.pro.core.common.async

sealed interface AppResult<out T> {
    data class Success<out T>(val data: T) : AppResult<T>
    data class Error(
        val code: String,
        val messageFa: String,
        val cause: Throwable? = null
    ) : AppResult<Nothing>
}
