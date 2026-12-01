plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.permission"
}

dependencies {
    api(project(":kit-core"))
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
