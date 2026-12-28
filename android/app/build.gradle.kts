import java.util.Properties

plugins {
    id("com.android.application") version "8.12.0"
    id("org.jetbrains.kotlin.android") version "2.1.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.20"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.1.20"
}

val client = Properties().apply {
    file("cloud/client.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
val endpoint = client.getProperty("CLIENT_URL", "")
require(endpoint.isEmpty() || endpoint.startsWith("postgresql://sankalp_client:"))
require(endpoint.none { it in "\"\\\r\n" })

android {
    namespace = "app.sankalp"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.sankalp"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "4.0"
        buildConfigField("String", "CLIENT_URL", "\"$endpoint\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        create("personal") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.maxHeapSize = "1536m"
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
        }
    }
}

kotlin {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
}

tasks.register<Copy>("exportApk") {
    dependsOn("assemblePersonal")
    from(layout.buildDirectory.file("outputs/apk/personal/Sankalp-personal.apk"))
    into("../output")
    rename { "Sankalp.apk" }
}
