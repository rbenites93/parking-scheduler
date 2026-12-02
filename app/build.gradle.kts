import java.time.Instant
import java.util.Properties

plugins {
    id("com.android.application") version "8.9.2"
    id("org.jetbrains.kotlin.android") version "2.1.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21"
}

val demoVersion = Properties().apply {
    rootProject.file("distribution/demo.properties").inputStream().use { load(it) }
}
val buildCommit = providers.environmentVariable("GITHUB_SHA").orElse("local").get()
require(buildCommit == "local" || buildCommit.matches(Regex("[0-9a-f]{40}")))
val buildDate = providers.environmentVariable("PARKING_BUILD_UTC")
    .orElse(Instant.now().toString()).get()
require(Instant.parse(buildDate).toString() == buildDate)

android {
    namespace = "br.com.parkingscheduler"
    compileSdk = 35
    defaultConfig {
        applicationId = "br.com.parkingscheduler"
        minSdk = 26
        targetSdk = 35
        buildConfigField("String", "BUILD_COMMIT", "\"$buildCommit\"")
        buildConfigField("String", "BUILD_DATE_UTC", "\"$buildDate\"")
        versionCode = 2
        versionName = "0.1.1"
    }
    flavorDimensions += "capability"
    productFlavors {
        create("bookker") { dimension = "capability" }
        create("demo") {
            dimension = "capability"
            applicationIdSuffix = ".demo"
            versionCode = demoVersion.getProperty("versionCode").toInt()
            versionName = demoVersion.getProperty("versionName")
        }
    }
    buildTypes {
        create("dev") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".dev"
            matchingFallbacks += "debug"
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
androidComponents {
    beforeVariants(selector().withBuildType("dev")) { variant ->
        variant.enable = variant.productFlavors.any { it.second == "demo" }
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
}
