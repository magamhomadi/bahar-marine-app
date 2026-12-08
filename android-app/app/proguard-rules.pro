-keep class com.bahar.navigation.data.local.** { *; }
-keep class com.bahar.navigation.data.** { *; }
-keep class com.bahar.navigation.location.** { *; }

# MapLibre Native SDK JNI calls
-keep class org.maplibre.android.** { *; }
-keep interface org.maplibre.android.** { *; }
-dontwarn org.maplibre.android.**

# Room Database
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.**

# Google Play Services Nearby Connections
-keep class com.google.android.gms.nearby.** { *; }
-dontwarn com.google.android.gms.nearby.**
