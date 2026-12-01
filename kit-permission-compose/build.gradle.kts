plugins {
    alias(libs.plugins.pandakit.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.panda.kit.permission.compose"
}

dependencies {
    api(project(":kit-permission"))
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.junit)
}
