plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
    id("org.jetbrains.kotlin.plugin.compose")
    // Потребляет baseline-prof.txt из модуля :baselineprofile
    id("androidx.baselineprofile")
}

fun getSigningValue(name: String): String? {
    val envValue = System.getenv(name)?.trim()
    if (!envValue.isNullOrEmpty()) return envValue

    val projectValue = project.findProperty(name)?.toString()?.trim()
    if (!projectValue.isNullOrEmpty()) return projectValue

    return null
}

val releaseStoreFile = getSigningValue("RELEASE_STORE_FILE")
val releaseStorePassword = getSigningValue("RELEASE_STORE_PASSWORD")
val releaseKeyAlias = getSigningValue("RELEASE_KEY_ALIAS")
val releaseKeyPassword = getSigningValue("RELEASE_KEY_PASSWORD")

val hasReleaseSigning = !releaseStoreFile.isNullOrEmpty() &&
    !releaseStorePassword.isNullOrEmpty() &&
    !releaseKeyAlias.isNullOrEmpty() &&
    !releaseKeyPassword.isNullOrEmpty()

android {
    namespace = "com.alertsua.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.alertsua.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 57

        versionName = "0.8.17"
        buildConfigField("String", "DEFAULT_API_BASE_URL", "\"http://173.242.53.129/api/v1\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }


    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    aaptOptions {
        // GeoJSON читаются через readBytes/mmap — не сжимаем в APK
        noCompress += listOf("geojson", "json")
    }
}

tasks.whenTaskAdded {
    if (name == "bundleRelease" && !hasReleaseSigning) {
        enabled = false
        logger.warn("Release signing is not configured. Bundle release task is disabled.")
    }
    if (name == "bundleRelease" && hasReleaseSigning) {
        doFirst {
            if (!hasReleaseSigning) {
                throw GradleException(
                    "Release signing is not configured. Set RELEASE_STORE_FILE, RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD.",
                )
            }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")

    baselineProfile(project(":baselineprofile"))

    implementation("androidx.core:core-ktx:1.15.0")
    // SplashScreen API: брендированный первый кадр вместо чёрного окна на cold start
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.maplibre.gl:android-sdk:13.6.0")
    // Общий HTTP-клиент с keep-alive пулом: poll-тики карты больше не открывают
    // новый TCP per request (HttpURLConnection + disconnect() убивал переиспользование)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.google.firebase:firebase-messaging-ktx:24.1.2")
    implementation("com.google.firebase:firebase-analytics-ktx:22.1.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("com.google.android.gms:play-services-ads:25.4.0")
    // CMP Google (IAB TCF): согласие на рекламу в ЕЭЗ, Великобритании и Швейцарии
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")
    // In-App Updates: немедленное/гибкое обновление из Play; await() для Task API
    implementation("com.google.android.play:app-update-ktx:2.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")
    // Явно фиксируем свежий WorkManager: транзитивный 2.7.0 (из play-services-ads)
    // падает на устройствах со страницами 16 КБ (WorkDatabase), 2.10+ это исправляет
    implementation("androidx.work:work-runtime:2.11.2")

    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    // Coil: загрузка/кэширование изображений с даунсэмплингом (Play Console: bitmap memory)
    implementation("io.coil-kt:coil-compose:2.7.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
