# Libraries ship their own R8 rules; app rules go here.

# WorkManager (used by the Glance widgets) creates its Room database by reflection; without this the release build crashes at launch.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
# Glance creates tap actions by class name.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
# Glance finds each widget by its class name. Merged or renamed, every widget would show the prayer times.
-keep class * extends androidx.glance.appwidget.GlanceAppWidget
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver
