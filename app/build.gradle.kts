import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val signingKey = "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"

android {
    namespace = "com.example.rule34video"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.rule34video"
        minSdk = 24
        targetSdk = 34
        // GitHub's run number rises with every new build
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 1
        versionCode = 100 + build
        versionName = "1.2.$build"
    }

    signingConfigs {
        create("release") {
            // The signing key is stored here as text, so no separate file can go missing
            val keyFile = layout.buildDirectory.file("signing/release.p12").get().asFile
            keyFile.parentFile.mkdirs()
            keyFile.writeBytes(Base64.getDecoder().decode(signingKey))
            storeFile = keyFile
            storeType = "PKCS12"
            storePassword = "android"
            keyAlias = "r34"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    lint {
        checkReleaseBuilds = false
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
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")

    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")

    // Video player
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.3.1")

    // Network + HTML parsing
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.17.2")

    // Image loading
    implementation("com.github.bumptech.glide:glide:4.16.0")
}