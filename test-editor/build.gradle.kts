plugins { id("com.android.application"); kotlin("android") }
android {
    namespace = "org.inputweave.fixture"
    compileSdk = 35
    defaultConfig {
        applicationId = "org.inputweave.fixture"; minSdk = 28; targetSdk = 35; versionCode = 1; versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    System.getenv("IW_DEBUG_KEYSTORE")?.let { signingConfigs.getByName("debug").storeFile = file(it) }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
