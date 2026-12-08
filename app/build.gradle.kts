import java.util.Properties
import java.security.KeyStore

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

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
        val testStore = KeyStore.getInstance(rootProject.file("signing/wifi-test.keystore"), "android".toCharArray())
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
    defaultConfig {
        applicationId = "com.liuzh.z8transfer"
        minSdk = 29
        targetSdk = 36
        versionCode = 23
        versionName = "0.17.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (privateSigningReady) create("privateRelease") {
            storeFile = rootProject.file(releaseProperties.getProperty("storeFile"))
            storePassword = releaseProperties.getProperty("storePassword")
            keyAlias = releaseProperties.getProperty("keyAlias")
            keyPassword = releaseProperties.getProperty("keyPassword")
        }
        create("wifiTest") {
            storeFile = rootProject.file("signing/wifi-test.keystore")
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
            applicationIdSuffix = ".wifi"
            isDebuggable = false
            signingConfig = signingConfigs.getByName("wifiTest")
            manifestPlaceholders["appLabel"] = "Z8 Transfer 测试版"
            matchingFallbacks += "release"
        }
    }
    buildFeatures { compose = true }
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
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.08.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.6.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
