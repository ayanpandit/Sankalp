plugins { id("com.android.application") version "8.12.0" }
val web = file("../../web")
val consoleAssets = layout.buildDirectory.dir("generated/console")
val bundleConsole = tasks.register<Exec>("bundleConsole") {
    workingDir(web)
    commandLine("npm", "run", "build", "--", "--mode", "mobile", "--outDir",
        consoleAssets.get().asFile.absolutePath, "--emptyOutDir")
}
tasks.named("preBuild") { dependsOn(bundleConsole) }
android {
    sourceSets["main"].assets.srcDir(consoleAssets)
    namespace = "app.sankalp.admin"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "2.1"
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
