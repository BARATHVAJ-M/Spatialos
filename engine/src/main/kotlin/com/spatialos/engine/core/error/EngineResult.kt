package com.spatialos.engine.core.error

/**
 * Functional monadic result container representing either a successful outcome [Success]
 * or a typed [EngineError] failure [Failure].
 */
sealed class EngineResult<out T> {

    data class Success<out T>(val data: T) : EngineResult<T>()

    data class Failure(val error: EngineError) : EngineResult<Nothing>()

    val isSuccess: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Failure

    fun getOrNull(): T? = when (this) {
        is Success -> data
        is Failure -> null
    }

    fun getOrThrow(): T = when (this) {
        is Success -> data
        is Failure -> throw error
    }

    inline fun <R> map(transform: (T) -> R): EngineResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Failure -> this
    }

    inline fun <R> flatMap(transform: (T) -> EngineResult<R>): EngineResult<R> = when (this) {
        is Success -> transform(data)
        is Failure -> this
    }

    inline fun onSuccess(action: (T) -> Unit): EngineResult<T> {
        if (this is Success) action(data)
        return this
    }

    inline fun onFailure(action: (EngineError) -> Unit): EngineResult<T> {
        if (this is Failure) action(error)
        return this
    }

    companion object {
        fun <T> success(data: T): EngineResult<T> = Success(data)
        fun failure(error: EngineError): EngineResult<Nothing> = Failure(error)
    }
}
