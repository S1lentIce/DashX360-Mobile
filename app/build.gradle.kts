plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.zivvoz.dashx360"
    compileSdk = if (file("libs/xendroid-core.aar").exists()) 35 else 34

    defaultConfig {
        applicationId = "com.zivvoz.dashx360"
        minSdk = if (file("libs/xendroid-core.aar").exists()) 29 else 24
        targetSdk = 34
        versionCode = 34
        versionName = "0.9.7"
        // A lab install never replaces the normal DashX360 package or its data.
        if (project.findProperty("dashCoreLab") == "true") {
            applicationIdSuffix = ".corelab"
            versionNameSuffix = "-corelab"
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    packaging { jniLibs { useLegacyPackaging = true } }

    buildTypes {
        release {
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

dependencies {
    testImplementation("junit:junit:4.13.2")
    if (file("libs/xendroid-core.aar").exists()) {
        implementation(files("libs/xendroid-core.aar"))
        implementation("androidx.documentfile:documentfile:1.0.1")
    }
    implementation("com.google.android.filament:filament-utils-android:1.56.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
