import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

fun resolveKeystorePath(raw: String): File {
    val direct = File(raw)
    if (direct.isAbsolute) return direct
    val fromRoot = File(rootProject.projectDir, raw)
    if (fromRoot.exists()) return fromRoot
    val fromModule = File(project.projectDir, raw)
    if (fromModule.exists()) return fromModule
    return fromRoot
}

android {
    namespace = "com.iamfaizankhalid.eyecare"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.iamfaizankhalid.eyecare"
        minSdk = 28
        targetSdk = 34
        versionCode = 10
        versionName = "1.3.4"
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                val storeFilePath = keystoreProperties.getProperty("storeFile")
                val storePasswordValue = keystoreProperties.getProperty("storePassword")
                val keyAliasValue = keystoreProperties.getProperty("keyAlias")
                val keyPasswordValue = keystoreProperties.getProperty("keyPassword")
                require(!storeFilePath.isNullOrBlank()) { "keystore.properties: storeFile is missing" }
                require(storePasswordValue != null) { "keystore.properties: storePassword is missing" }
                require(!keyAliasValue.isNullOrBlank()) { "keystore.properties: keyAlias is missing" }
                require(keyPasswordValue != null) { "keystore.properties: keyPassword is missing" }
                storeFile = resolveKeystorePath(storeFilePath)
                storePassword = storePasswordValue
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        release {
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
