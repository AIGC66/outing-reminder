plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nih.outingreminder"
    // compileSdk 36：Backdrop 1.0.6 / Compose 1.10.3 等依赖的 AAR 元数据要求
    // 用 API 36 编译；targetSdk 仍为 34（Android 14），运行时行为不变
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nih.outingreminder"
        // minSdk 23：Compose 1.10.3 的 foundation 要求至少 23（Android 6.0），
        // 21 装不上。targetSdk 仍为 34（Android 14）
        minSdk = 23
        targetSdk = 34
        versionCode = 12
        versionName = "2.0.3"
    }

    signingConfigs {
        create("release") {
            // 用旧 keystore 重签（与 v1.x 的 build.sh 一致），否则覆盖安装会失败
            storeFile = file("/home/hatch/workspace/android-outing-reminder/build/release.keystore")
            storePassword = "outing123"
            keyAlias = "outing"
            keyPassword = "outing123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Kotlin 2.3 强制用 compilerOptions DSL，旧 kotlinOptions 已移除
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
                "META-INF/*.version",
                "META-INF/kotlin-project-structure-metadata.json",
                // 各库自带的 LICENSE/NOTICE 文本重复
                "META-INF/**/LICENSE.txt",
                "META-INF/**/NOTICE.txt",
                // 多个 KMP 库都带同名 manifest 文件，内容相同，排除即可
                "commonMain/default/manifest",
                // Kotlin/Native 元数据，Android 运行时用不上，多个库重复
                "commonMain/**"
            )
        }
    }

    lint {
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    // androidx Compose BOM 2024.09.00（Compose 1.7.5）；Backdrop 1.0.6 依赖 Compose 1.10.3，
    // Gradle 冲突解决后实际用 1.10.3。代码只用 androidx.compose.*，不用改
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // Kyant Backdrop 原库 1.0.6（androidx Compose 构建，minSdk 21，Apache 2.0）
    // 与 2.0.2 同一套 drawBackdrop/blur/lens/vibrancy API，Glass.kt 不用改
    // https://github.com/Kyant0/AndroidLiquidGlass
    implementation("io.github.kyant0:backdrop:1.0.6")
    // Kyant Shapes（Backdrop 的依赖，显式声明以用 RoundedRectangle / Capsule）
    implementation("io.github.kyant0:shapes:1.2.0")
}
