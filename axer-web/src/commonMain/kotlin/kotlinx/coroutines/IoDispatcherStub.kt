package kotlinx.coroutines

// kotlinx.coroutines has no Dispatchers.IO on web, and axer's common code uses it (through the
// `kotlinx.coroutines.IO` import, as on native). The browser has one thread anyway.
val Dispatchers.IO: CoroutineDispatcher
    get() = Dispatchers.Default
