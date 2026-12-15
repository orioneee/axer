package io.github.orioneee.internal.domain.other

sealed class DataState<T>{
    class Loading<T>() : DataState<T>()
    data class Success<T>(val data: T) : DataState<T>()

    /** Terminal failure (bad query, incompatible server…): shown instead of loading forever. */
    data class Error<T>(val message: String) : DataState<T>()
}