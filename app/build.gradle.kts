plugins { id("com.android.application"); kotlin("android"); kotlin("plugin.serialization") }
android {
    namespace = "org.inputweave.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "org.inputweave.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 6
        versionName = "1.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        System.getenv("IW_DEBUG_KEYSTORE")?.let { signingConfigs.getByName("debug").storeFile = file(it) }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Release signing is injected locally or in CI; never commit a keystore.
            val store = System.getenv("IW_KEYSTORE")
            if (store != null) {
                signingConfig = signingConfigs.create("distribution") {
                    storeFile = file(store)
                    storePassword = System.getenv("IW_STORE_PASSWORD")
                    keyAlias = System.getenv("IW_KEY_ALIAS")
                    keyPassword = System.getenv("IW_KEY_PASSWORD")
                }
            }
        }
        create("preview") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            versionNameSuffix = "-preview"
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true; aidl = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            test.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
            System.getenv("IW_ROBOLECTRIC_JARS")?.let { directory ->
                test.systemProperty("robolectric.dependency.dir", directory)
                test.systemProperty("robolectric.offline", "true")
            }
        }
    }
    lint { abortOnError = true; checkReleaseBuilds = true }
}
dependencies {
    implementation(project(":core"))
    implementation(project(":extension-api"))
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
