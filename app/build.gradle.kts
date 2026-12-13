plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.kiloxgo.kuri"
    compileSdk = 36
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "com.kiloxgo.kuri"
        minSdk = 30
        targetSdk = 36
        versionCode = 2
        versionName = "0.1.1"
    }

    buildTypes {
        release {
            // 暂用本机调试签名，可以直接覆盖安装调试版。
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures { compose = true }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2g"
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                // 可选：-Pkuri.live=<目录>，用真实页面检查解析器。
                (project.findProperty("kuri.live") as String?)?.let { dir -> it.systemProperty("kuri.live", dir) }
                it.systemProperty("kuri.shots", layout.buildDirectory.dir("screenshots").get().asFile.path)
            }
        }
    }
}

dependencies {
    implementation(project(":miglass-compose"))
    implementation("androidx.compose.animation:animation:1.9.5")
    implementation("androidx.compose.foundation:foundation:1.9.5")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("org.jsoup:jsoup:1.21.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4:1.9.5")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.9.5")
}
