package io.github.orioneee

// Like the JVM's default (ThreadGroup.uncaughtException): print and let only this
// thread die. Exiting the process here would kill the app for an exception in any
// background thread.
internal actual fun logAboutException(exception: Throwable) {
    System.err.print("Exception in thread \"${Thread.currentThread().name}\" ")
    exception.printStackTrace()
}
