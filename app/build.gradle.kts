import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("org.jetbrains.kotlin.plugin.compose")
}

val planifyLocalProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use(::load)
    }
}

val planifyApiTarget = providers.gradleProperty("planifyApiTarget")
    .orElse("emulator")
    .get()
    .lowercase()
val planifyDeviceApiBaseUrl = providers.gradleProperty("planifyDeviceApiBaseUrl")
    .orElse(planifyLocalProperties.getProperty("PLANIFY_DEVICE_API_BASE_URL").orEmpty())
    .get()
val planifyDebugApiBaseUrl = when (planifyApiTarget) {
    "emulator" -> "http://10.0.2.2/planify_api/"
    "device" -> {
        require(planifyDeviceApiBaseUrl.startsWith("http://") || planifyDeviceApiBaseUrl.startsWith("https://")) {
            "Set PLANIFY_DEVICE_API_BASE_URL in local.properties before building with -PplanifyApiTarget=device."
        }
        planifyDeviceApiBaseUrl.let { if (it.endsWith("/")) it else "$it/" }
    }
    else -> throw GradleException("Unknown planifyApiTarget '$planifyApiTarget'. Use emulator or device.")
}
val planifyReleaseApiBaseUrl = providers.gradleProperty("planifyReleaseApiBaseUrl")
    .orElse(planifyLocalProperties.getProperty("PLANIFY_RELEASE_API_BASE_URL").orEmpty())
    .get()
require(planifyReleaseApiBaseUrl.isBlank() || planifyReleaseApiBaseUrl.startsWith("https://")) {
    "PLANIFY_RELEASE_API_BASE_URL must use HTTPS."
}

android {
    namespace = "com.example.planify"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.planify"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // Isolasi pengujian yang mengganti sesi dan indeks alarm dari instalasi harian.
            if (providers.gradleProperty("planifyAudit").orNull == "true") {
                applicationIdSuffix = ".audit"
            }
            buildConfigField("String", "PLANIFY_API_BASE_URL", "\"$planifyDebugApiBaseUrl\"")
        }
        release {
            // Keep empty until the production HTTPS domain has been configured.
            buildConfigField("String", "PLANIFY_API_BASE_URL", "\"$planifyReleaseApiBaseUrl\"")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    buildFeatures {
        compose = true
        viewBinding = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {

    // Jetpack Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.androidx.activity.compose)
    debugImplementation(libs.androidx.ui.tooling)

    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)

    // Retrofit, Gson converter, dan OkHttp
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    debugImplementation(libs.okhttp.logging.interceptor)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
