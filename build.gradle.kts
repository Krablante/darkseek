plugins {
    id("com.android.application") version "9.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10"
    id("com.google.devtools.ksp") version "2.3.6"
}
android {
    namespace = "com.krablante.darkseek"
    compileSdk = 36
    defaultConfig {
        minSdk = 29
        targetSdk = 36
        versionCode = 27
        versionName = "1.13.0"
    }
    buildFeatures { compose = true; buildConfig = true }
    sourceSets.getByName("main") {
        assets.directories.add("build/voice/assets")
        jniLibs.directories.add("build/voice/lib")
    }
    androidResources.noCompress += listOf("tzf", "onnx")
    buildTypes.getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
    val signing = file(System.getenv("DARKSEEK_SIGNING") ?: "../../state/projects/darkseek")
    if (signing.resolve("pass").exists()) {
        signingConfigs.create("personal") {
            storeFile = signing.resolve("release.p12")
            keyAlias = "darkseek"
            storePassword = signing.resolve("pass").readText().trim()
            keyPassword = storePassword
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("personal")
    }
    buildTypes.getByName("debug").applicationIdSuffix = ".debug"
    packaging.resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/INDEX.LIST")
}
val buildVoice by tasks.registering(Exec::class) {
    inputs.dir("src/voice")
    outputs.dir("build/voice")
    commandLine("bash", "src/voice/build.sh")
}
tasks.named("preBuild") { dependsOn(buildVoice) }
configurations.configureEach { exclude(group = "org.jetbrains", module = "annotations-java5") }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.03.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.datastore:datastore-preferences:1.2.0")
    implementation("androidx.room:room-runtime:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    constraints { implementation("org.bouncycastle:bcpkix-jdk15to18:1.87") }
    for (plugin in listOf("core", "ext-tables", "ext-latex", "ext-strikethrough", "inline-parser")) {
        implementation("io.noties.markwon:$plugin:4.6.2")
    }
}
