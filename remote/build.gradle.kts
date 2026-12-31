plugins { id("com.android.application") }

android {
    namespace = "com.lwrnc.glassremote"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.lwrnc.glassremote"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes { release { signingConfig = signingConfigs.getByName("debug") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies { implementation("com.journeyapps:zxing-android-embedded:4.3.0") }
