# Keep public Panda Kit Reminder API contracts, models, and enums intact in minified R8 host apps.
-keep @androidx.annotation.Keep class com.panda.kit.reminder.** { *; }

-keep class com.panda.kit.reminder.PandaReminder { *; }
-keep interface com.panda.kit.reminder.PandaReminderController { *; }
-keep class com.panda.kit.reminder.PandaReminderConfig { *; }
-keep class com.panda.kit.reminder.PandaReminderConfigKt { *; }
-keep class com.panda.kit.reminder.PandaReminderConfig$Companion { *; }
-keep class com.panda.kit.reminder.PandaReminderConfig$* { *; }
-keep class com.panda.kit.reminder.ReminderSchedule { *; }
-keep class com.panda.kit.reminder.ReminderSchedule$* { *; }
-keep class com.panda.kit.reminder.ReminderDisplayType { *; }
-keep class com.panda.kit.reminder.ReminderDisplayType$* { *; }
-keepclassmembers enum com.panda.kit.reminder.ReminderDisplayType {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep class com.panda.kit.reminder.ReminderDismissSource { *; }
-keep class com.panda.kit.reminder.ReminderDismissSource$* { *; }
-keepclassmembers enum com.panda.kit.reminder.ReminderDismissSource {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep class com.panda.kit.reminder.ReminderUiModel { *; }
-keep class com.panda.kit.reminder.ReminderUiActions { *; }
-keep class com.panda.kit.reminder.PandaReminderStyle { *; }
-keep class com.panda.kit.reminder.PandaReminderStyle$Companion { *; }
-keep interface com.panda.kit.reminder.PandaReminderXmlBinder { *; }
-keep interface com.panda.kit.reminder.PandaReminderFullscreenRenderer { *; }
-keep interface com.panda.kit.reminder.PandaReminderIntentFactory { *; }
-keep class com.panda.kit.reminder.PandaReminderCallbacks { *; }
-keep interface com.panda.kit.reminder.ReminderEvent { *; }
-keep class com.panda.kit.reminder.ReminderEvent$* { *; }
-keep interface com.panda.kit.reminder.PandaReminderListener { *; }
-keep class com.panda.kit.reminder.ReminderLaunchPayload { *; }
-keep class com.panda.kit.reminder.ReminderIntentKeys { *; }

# Keep Android OS manifest-instantiated receivers and lockscreen activity constructors.
-keep public class com.panda.kit.reminder.internal.ReminderAlarmReceiver {
    public <init>();
}
-keep public class com.panda.kit.reminder.internal.ReminderBootReceiver {
    public <init>();
}
-keep public class com.panda.kit.reminder.ui.FullscreenReminderActivity {
    public <init>();
}
