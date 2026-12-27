-dontwarn java.lang.management.**
-dontwarn java.time.zone.ZoneRulesProvider
-keepclassmembers class androidx.room.RoomDatabase$Builder {
    *** queryCallback*;
}
