plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.shinyaigeek.openui.glance"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.all { it.systemProperty("openui.fixtures", file("src/test/resources/fixtures/1.0").path) }
    }
}

kotlin {
    compilerOptions {
        // The parser and evaluator of com.openui:openui-lang are public but opt-in; this renderer is one
        // of the "OpenUI's own modules" kind of consumer, so it opts in once here and pins the version.
        optIn.add("com.openui.lang.OpenUIInternalApi")
    }
}

dependencies {
    api("com.openui:openui-lang:1.3.0")
    api("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.glance:glance-material3:1.2.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
