plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.update"
}

dependencies {
    api(project(":kit-core"))
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.play.app.update.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
