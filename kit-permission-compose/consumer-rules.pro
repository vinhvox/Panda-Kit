# Keep public Panda Permission Compose bridge intact under R8.
-keep class com.panda.kit.permission.compose.PandaPermissionCompose { *; }
-keep class com.panda.kit.permission.compose.PandaPermissionState { *; }
-keep class com.panda.kit.permission.compose.PandaPermissionDialogCardKt { *; }
