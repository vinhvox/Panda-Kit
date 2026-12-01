plugins {
    alias(libs.plugins.pandakit.library)
}

android {
    namespace = "com.panda.kit.reminder.testing"
}

dependencies {
    api(project(":kit-reminder"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
