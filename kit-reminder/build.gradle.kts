plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.reminder"
}

dependencies {
    api(project(":kit-core"))
    api(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
