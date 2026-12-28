plugins { id("com.android.application") version "8.12.0" }
android {
    namespace = "app.sankalp.admin"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}
tasks.register<Copy>("exportApk") {
    dependsOn("assembleRelease")
    from(layout.buildDirectory.file("outputs/apk/release/Admin-release.apk"))
    into("../output")
    rename { "Sankalp-Admin.apk" }
}
