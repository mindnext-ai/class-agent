plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jlleitschuh.gradle.ktlint")
    jacoco
}

android {
    namespace = "com.classagent.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.classagent.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "0.6.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    flavorDimensions += "asr"
    productFlavors {
        create("slim") {
            dimension = "asr"
            versionNameSuffix = "-slim"
        }
        create("offline") {
            dimension = "asr"
            versionNameSuffix = "-offline-asr"
        }
    }

    androidResources {
        noCompress += listOf("onnx", "txt")
    }

    buildTypes {
        getByName("debug") {
            val debugUrl = (project.findProperty("CLASS_AGENT_DEBUG_API_BASE_URL") as? String)
                ?: (project.findProperty("CLASS_AGENT_API_BASE_URL") as? String)
                ?: "https://api.classagent.example/api/v1"
            buildConfigField("String", "API_BASE_URL", "\"$debugUrl\"")
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (project.findProperty("smokeTestDebugSign") == "true") {
                signingConfig = signingConfigs.getByName("debug")
            }
            val releaseUrl = (project.findProperty("CLASS_AGENT_RELEASE_API_BASE_URL") as? String)
                ?: (project.findProperty("CLASS_AGENT_API_BASE_URL") as? String)
                ?: "https://api.classagent.example/api/v1"
            buildConfigField("String", "API_BASE_URL", "\"$releaseUrl\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

ktlint {
    android.set(true)
    ignoreFailures.set(false)
    filter {
        exclude("**/generated/**")
        exclude("**/build/**")
    }
}

jacoco {
    toolVersion = "0.8.13"
}

tasks.withType<Test>().configureEach {
    configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

tasks.register<JacocoReport>("jacocoTestReport") {
    dependsOn("testSlimDebugUnitTest")
    reports {
        xml.required.set(true)
        csv.required.set(true)
        html.required.set(true)
    }
    val fileFilter = listOf(
        "**/R.class",
        "**/R$*.class",
        "**/BuildConfig.*",
        "**/Manifest*.*",
        "**/*Test*.*",
    )
    val debugTree = fileTree(layout.buildDirectory.dir("intermediates/built_in_kotlinc/slimDebug/compileSlimDebugKotlin/classes")) {
        exclude(fileFilter)
    }
    classDirectories.setFrom(debugTree)
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(
        fileTree(layout.buildDirectory) {
            include("jacoco/testSlimDebugUnitTest.exec", "outputs/unit_test_code_coverage/slimDebugUnitTest/testSlimDebugUnitTest.exec")
        },
    )
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.06.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.media:media:1.7.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")

    // PrismalAGSL (MIT License, Copyright 2026 Saurav Sajeev)
    implementation("com.github.styropyr0.PrismalAGSL:Prismal:v1.0.9")

    // On-device offline Chinese ASR (bundled ONLY in the `offline` product flavor)
    add("offlineImplementation", files("libs/sherpa-onnx-static-link-onnxruntime-2.0.4.aar"))

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
