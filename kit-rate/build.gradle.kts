plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.rate"
}

dependencies {
    api(project(":kit-core"))
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.play.review.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
