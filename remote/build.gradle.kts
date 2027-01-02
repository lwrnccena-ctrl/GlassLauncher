plugins { id("com.android.application") }

android {
    namespace = "com.lwrnc.glassremote"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.lwrnc.glassremote"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.9"
    }
    // Same key on every GitHub build, so a new version installs over the old one.
    val key = System.getenv("KEYSTORE_PATH")
    signingConfigs {
        if (key != null) create("release") {
            storeFile = file(key)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }
    buildTypes { release { signingConfig = signingConfigs.getByName(if (key != null) "release" else "debug") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies { implementation("com.google.android.gms:play-services-code-scanner:16.1.0") }
