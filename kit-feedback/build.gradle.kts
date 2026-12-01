plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.feedback"
}

dependencies {
    api(project(":kit-core"))
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
