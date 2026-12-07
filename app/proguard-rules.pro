# Add project specific ProGuard rules here.

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keep class com.eventstracker.data.local.RemindlyDatabase { *; }
-keep class com.eventstracker.data.local.RemindlyDatabase_Impl { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public <init>();
}
-dontwarn androidx.room.paging.**

# Hilt / Dagger & WorkManager (@HiltWorker)
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep @androidx.hilt.work.HiltWorker class * { *; }
-keepclassmembers class * extends androidx.work.WorkerFactory { *; }
-keep class androidx.hilt.work.** { *; }
-keep class androidx.work.** { *; }

# Glance Widgets
-keep class androidx.glance.** { *; }
-keep class com.eventstracker.widgets.** { *; }
-keepclassmembers class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keepclassmembers class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
