import java.net.URI

plugins {
    alias(libs.plugins.android.application)
}

val authBaseUrl = providers.gradleProperty("vaosanApiBaseUrl")

fun apiUrlLiteral(value: String, allowHttp: Boolean): String {
    if (value.isEmpty()) return "\"\""
    val url = URI(value)
    require((url.scheme == "https" || allowHttp && url.scheme == "http") && url.host != null &&
            url.userInfo == null && url.query == null && url.fragment == null) {
        "vaosanApiBaseUrl phải là URL HTTP(S) hợp lệ. Bản release yêu cầu HTTPS."
    }
    return "\"${value.trimEnd('/')}/\""
}

android {
    namespace = "com.nhom10.appquanlysanbong"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.nhom10.appquanlysanbong"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL",
                apiUrlLiteral(authBaseUrl.orElse("http://10.0.2.2:5080/").get(), allowHttp = true))
        }
        release {
            // Gradle cấu hình tất cả build type, kể cả khi đang chạy assembleDebug.
            val releaseUrl = providers.gradleProperty("vaosanReleaseApiBaseUrl").orElse("").get()
            buildConfigField("String", "API_BASE_URL", apiUrlLiteral(releaseUrl, allowHttp = false))
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.auth.retrofit)
    implementation(libs.auth.gson)
    implementation(libs.okhttp)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
