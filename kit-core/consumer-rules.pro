# Keep public Panda Kit Core contracts intact when consumed by minified R8 host apps.
-keep class com.panda.kit.core.PandaKitError { *; }
-keep class com.panda.kit.core.PandaKitError$Code { *; }
-keep class com.panda.kit.core.PandaKitResult { *; }
-keep class com.panda.kit.core.PandaKitResult$* { *; }
-keep interface com.panda.kit.core.PandaKitEventTracker { *; }
-keep class com.panda.kit.core.PandaKit { *; }
-keep interface com.panda.kit.core.PandaLowRatingHandler { *; }
-keep class com.panda.kit.core.PandaKitSharedConfig { *; }
-keep class com.panda.kit.core.PandaKitSharedConfig$Builder { *; }
-keep class com.panda.kit.core.PandaKitBrandColors { *; }
-keep class com.panda.kit.core.PandaKitAnalytics { *; }
-keep class com.panda.kit.core.PandaTrackedEvent { *; }
-keep class com.panda.kit.core.PandaTrackingEvents { *; }
-keep class com.panda.kit.core.PandaTrackingParams { *; }
-keep class com.panda.kit.core.PandaKitLog { *; }
-keep interface com.panda.kit.core.PandaKitLogger { *; }
-keep enum com.panda.kit.core.PandaKitLogger$Level { *; }

