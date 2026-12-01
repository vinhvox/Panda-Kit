# Keep public Panda Kit Update contracts and @Keep models intact when consumed by R8 host apps.
-keep @androidx.annotation.Keep class com.panda.kit.update.** { *; }
-keep interface com.panda.kit.update.PandaUpdateController { *; }
-keep interface com.panda.kit.update.PandaUpdateListener { *; }
-keep interface com.panda.kit.update.PandaUpdateXmlBinder { *; }
-keep interface com.panda.kit.update.PandaUpdateDialogRenderer { *; }
-keep class com.panda.kit.update.PandaUpdateConfig$Builder { *; }
-keep class com.panda.kit.update.PandaUpdateConfig$Companion { *; }
-keep class com.panda.kit.update.PandaUpdateConfigKt { *; }
-keep class com.panda.kit.update.PandaUpdateStyle$Companion { *; }
-keep class com.panda.kit.update.UpdatePolicy$Companion { *; }
-keepclassmembers enum com.panda.kit.update.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
