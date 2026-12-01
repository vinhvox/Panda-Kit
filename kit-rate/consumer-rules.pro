# Keep public Panda Kit Rate contracts and @Keep models intact when consumed by R8 host apps.
-keep @androidx.annotation.Keep class com.panda.kit.rate.** { *; }
-keep interface com.panda.kit.rate.PandaRateController { *; }
-keep interface com.panda.kit.rate.PandaRateListener { *; }
-keep interface com.panda.kit.rate.PandaRateXmlBinder { *; }
-keep interface com.panda.kit.rate.PandaRateDialogRenderer { *; }
-keep class com.panda.kit.rate.PandaRateConfig$Builder { *; }
-keep class com.panda.kit.rate.PandaRateConfig$Companion { *; }
-keep class com.panda.kit.rate.PandaRateStyle$Companion { *; }
-keep class com.panda.kit.rate.RateDialogContent$Companion { *; }
-keep class com.panda.kit.rate.PandaRateConfigKt { *; }
-keepclassmembers enum com.panda.kit.rate.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
