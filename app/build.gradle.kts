plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// The app-specific SDK is supplied by its owner, never committed to Git.
val sonaEnabled = project.findProperty("dashSona") == "true"
val sonaDir = file("sona-sdk")
if (sonaEnabled) {
    require(sonaDir.resolve("include/sona.h").isFile &&
        sonaDir.resolve("lib/arm64-v8a/libsona.so").isFile &&
        sonaDir.resolve("lib/x86_64/libsona.so").isFile &&
        sonaDir.resolve("assets/sona/sona-licence.json").isFile &&
        sonaDir.resolve("assets/sona/sona-catalogue.bin").isFile) {
        "Install your licensed Android SDK with tools/install_sona_sdk.py first."
    }
}
android {
    namespace = "com.zivvoz.dashx360"
    if (sonaEnabled) {
        ndkVersion = "29.0.14206865"
        externalNativeBuild { cmake { path = file("src/main/cpp/sona/CMakeLists.txt"); version = "3.30.3" } }
        sourceSets.getByName("main").assets.srcDir(sonaDir.resolve("assets"))
    }
    compileSdk = if (file("libs/xendroid-core.aar").exists()) 35 else 34

    defaultConfig {
        applicationId = "com.zivvoz.dashx360"
        minSdk = if (file("libs/xendroid-core.aar").exists()) 29 else 24
        targetSdk = 34
        versionCode = 40
        versionName = "0.9.13"
        if (sonaEnabled) {
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
            externalNativeBuild { cmake { arguments += "-DSONA_SDK_DIR=${sonaDir.absolutePath.replace('\\', '/')}" } }
        }
        // A lab install never replaces the normal DashX360 package or its data.
        if (sonaEnabled) {
            require(project.findProperty("dashCoreLab") != "true") { "Use separate SDK and core lab builds." }
            applicationIdSuffix = ".sonalab"
            versionNameSuffix = "-sonalab"
        } else if (project.findProperty("dashCoreLab") == "true") {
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
