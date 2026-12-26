-dontwarn java.lang.management.**
-keepclassmembers class androidx.room.RoomDatabase$Builder {
    *** queryCallback*;
}
