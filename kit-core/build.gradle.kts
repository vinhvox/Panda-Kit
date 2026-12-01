plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.core"
}

dependencies {
    api(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.activity)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
