package io.github.orioneee

import androidx.room.RoomDatabase

fun <T : RoomDatabase> RoomDatabase.Builder<T>.withAxer(): RoomDatabase.Builder<T> = this
