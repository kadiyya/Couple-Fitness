plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "com.couplefitness.app"
    compileSdk = 36

    // A fixed debug key, so "Sign in with Google" works with one SHA-1 fingerprint registered in Firebase
    // no matter which machine builds the APK (see README).
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    defaultConfig {
        applicationId = "com.couplefitness.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "0.3.0"
        // Optional: put your Firebase project's google-services.json at app/google-services.json and it is built
        // into the app, so friends only tap "Google ile bağlan" (no pasting). Not committed (.gitignore).
        val gs = file("google-services.json")
        val cfg = if (gs.exists()) gs.readText() else ""
        buildConfigField("String", "FIREBASE_CONFIG", "\"" + cfg.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", "") + "\"")
    }

    // "full" is the real game; "sandbox" is a separate app with 9,999,999 points and everything unlocked,
    // for trying out the gym, items and cosmetics. Both install side by side.
    flavorDimensions += "edition"
    productFlavors {
        create("full") {
            dimension = "edition"
            resValue("string", "app_name", "Fit Pals")
            buildConfigField("boolean", "SANDBOX", "false")
        }
        create("sandbox") {
            dimension = "edition"
            applicationIdSuffix = ".sandbox"
            versionNameSuffix = "-sandbox"
            resValue("string", "app_name", "Fit Pals Sandbox")
            buildConfigField("boolean", "SANDBOX", "true")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    packaging {
        resources {
            excludes += setOf("META-INF/*", "META-INF/versions/**")
        }
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // Robolectric's SDK jar can be pre-downloaded (e.g. on CI behind a proxy):
                // set ROBOLECTRIC_DEPS_DIR to a folder holding android-all-instrumented-*.jar.
                System.getenv("ROBOLECTRIC_DEPS_DIR")?.let {
                    test.systemProperty("robolectric.offline", "true")
                    test.systemProperty("robolectric.dependency.dir", it)
                }
                test.maxHeapSize = "3g"
                System.getenv("FIREBASE_EMULATOR")?.let { test.environment("FIREBASE_EMULATOR", it) }
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.anthropic:anthropic-java:3.16.0")
    implementation(platform("com.google.firebase:firebase-bom:34.6.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    // Gemini through the user's Firebase project (no API key needed; free Gemini Developer API tier)
    implementation("com.google.firebase:firebase-ai")
    // "Sign in with Google" (links the anonymous account)
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    // Health Connect: auto-verify sleep / exercise / water / steps
    implementation("androidx.health.connect:connect-client:1.1.0")
    // Reminder notifications
    implementation("androidx.work:work-runtime-ktx:2.11.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.52.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.52.0")
}
