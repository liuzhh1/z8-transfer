import java.util.Properties
import java.security.KeyStore
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// An upgrade-compatible local build may reference the existing key without copying it into source.
val compatibilityKeyStore = providers.environmentVariable("Z8_COMPAT_STORE").orNull?.let { file(it) }
    ?: rootProject.file("signing/wifi-test.keystore")
val releasePropertiesFile = providers.environmentVariable("Z8_SIGNING_PROPERTIES").orNull?.let { file(it) }
    ?: rootProject.file("signing/release.properties")
val releaseProperties = Properties().apply { if (releasePropertiesFile.isFile) releasePropertiesFile.inputStream().use(::load) }
val privateSigningReady = listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all { !releaseProperties.getProperty(it).isNullOrBlank() }
val verifyPrivateReleaseSigning = tasks.register("verifyPrivateReleaseSigning") {
    doLast {
        check(privateSigningReady) { "Release requires a private signing key. Set Z8_SIGNING_PROPERTIES; use assembleBeta for public test builds." }
        val privateFile = rootProject.file(releaseProperties.getProperty("storeFile"))
        val privateStore = KeyStore.getInstance(privateFile, releaseProperties.getProperty("storePassword").toCharArray())
        val alias = releaseProperties.getProperty("keyAlias")
        check(privateStore.isKeyEntry(alias)) { "Release signing alias must contain a private key" }
        val testStore = KeyStore.getInstance(compatibilityKeyStore, "android".toCharArray())
        check(!privateStore.getCertificate(alias).encoded.contentEquals(testStore.getCertificate("z8wifi").encoded)) {
            "The public test certificate must never sign Release"
        }
    }
}
tasks.configureEach {
    if (name in listOf("assembleRelease", "packageRelease", "bundleRelease", "signReleaseBundle")) dependsOn(verifyPrivateReleaseSigning)
}

android {
    namespace = "com.liuzh.z8transfer"
    compileSdk = 36
    testBuildType = "beta"
    defaultConfig {
        applicationId = "com.liuzh.z8transfer"
        minSdk = 29
        targetSdk = 36
        versionCode = 42
        versionName = "0.27.0"
        testInstrumentationRunner = "com.liuzh.z8transfer.scoring.NimaInstrumentation"
        testProguardFiles("proguard-test-rules.pro")
    }
    signingConfigs {
        if (privateSigningReady) create("privateRelease") {
            storeFile = rootProject.file(releaseProperties.getProperty("storeFile"))
            storePassword = releaseProperties.getProperty("storePassword")
            keyAlias = releaseProperties.getProperty("keyAlias")
            keyPassword = releaseProperties.getProperty("keyPassword")
        }
        create("wifiTest") {
            storeFile = compatibilityKeyStore
            storePassword = "android"
            keyAlias = "z8wifi"
            keyPassword = "android"
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".wifi"
            signingConfig = signingConfigs.getByName("wifiTest")
            manifestPlaceholders["appLabel"] = "Z8 Transfer Wi-Fi"
        }
        release {
            isDebuggable = false
            if (privateSigningReady) signingConfig = signingConfigs.getByName("privateRelease")
            isMinifyEnabled = true
            manifestPlaceholders["appLabel"] = "Z8 Transfer"
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        create("beta") {
            initWith(getByName("release"))
            ndk { abiFilters += "arm64-v8a" }
            applicationIdSuffix = ".wifi"
            isDebuggable = false
            signingConfig = signingConfigs.getByName("wifiTest")
            manifestPlaceholders["appLabel"] = "Z8 Transfer"
            matchingFallbacks += "release"
        }
    }
    buildFeatures { compose = true }
    androidResources { noCompress += "tflite" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isReturnDefaultValues = false
        unitTests.isIncludeAndroidResources = true
    }
    lint { abortOnError = true }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(files("libs/litert-1.4.2.aar", "libs/litert-api-1.4.2.aar"))
    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.espresso:espresso-core:3.6.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

val verifyScoringAssets = tasks.register("verifyScoringAssets") {
    val expected = mapOf(
        "src/main/assets/scoring/blaze_face_short_range.tflite" to "b4578f35940bf5a1a655214a1cce5cab13eba73c1297cd78e1a04c2380b0152f",
        "src/main/assets/scoring/nima_mobilenet_ava.tflite" to "0a1aebdc35f055fda21a7ed9ee142e558397438c49eda7f54221dbb75f862d60",
        "libs/litert-1.4.2.aar" to "9b02cdf9db0a698b341b59e75c54ab8221d6304577cc43830d01024caf1fca74",
        "libs/litert-api-1.4.2.aar" to "66c2ba8086bd5cbf89bec2bd81c3de6c1a852312829cd55bc30c9dd26ffa357c",
    )
    inputs.files(expected.keys.map { project.file(it) })
    doLast {
        expected.forEach { (path, digest) ->
            val asset = project.file(path)
            check(asset.isFile) { "Missing offline scoring asset: $path" }
            val actual = MessageDigest.getInstance("SHA-256").digest(asset.readBytes())
                .joinToString("") { "%02x".format(it) }
            check(actual == digest) { "Offline scoring asset checksum mismatch: $path" }
        }
    }
}
tasks.named("preBuild").configure { dependsOn(verifyScoringAssets) }
