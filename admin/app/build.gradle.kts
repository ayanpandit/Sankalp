plugins { id("com.android.application") version "8.12.0" }
val web = file("../../web")
providers.exec {
    workingDir(web)
    commandLine("node", "lan.mjs")
}.result.get().assertNormalExitValue()
val adminResources = tasks.register<Copy>("adminResources") {
    from(web.resolve(".lan/ca.pem"))
    into(layout.buildDirectory.dir("generated/adminRes/raw"))
}
tasks.named("preBuild") { dependsOn(adminResources) }
android {
    sourceSets["main"].res.srcDir(layout.buildDirectory.dir("generated/adminRes"))
    buildFeatures { buildConfig = true }
    namespace = "app.sankalp.admin"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
        buildConfigField("String", "ORIGIN", "\"" + web.resolve(".lan/origin").readText() + "\"")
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
