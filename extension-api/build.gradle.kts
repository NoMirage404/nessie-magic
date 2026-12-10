plugins { id("com.android.library"); kotlin("android") }
android {
    namespace = "org.inputweave.extension"
    compileSdk = 35
    defaultConfig { minSdk = 28 }
    buildFeatures { aidl = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
