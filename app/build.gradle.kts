plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nearplay.vpn"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nearplay.vpn"
        minSdk = 24
        targetSdk = 35
        versionCode = 5
        versionName = "1.4.0"
        // معمارية الموبايلات الحديثة + x86_64 للمحاكي
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    // مفتاح توقيع ثابت: عشان كل نسخة جديدة تتسطّب فوق القديمة من غير مسح.
    // ملحوظة: المفتاح موجود في المستودع، وده مناسب للاستخدام الشخصي. قبل النشر على المتجر اعمل مفتاح خاص وسرّي.
    signingConfigs {
        create("top10") {
            storeFile = file("top10.jks")
            storePassword = "53869e4bdb48b9ab53ffb87927196f1f"
            keyAlias = "top10"
            keyPassword = "53869e4bdb48b9ab53ffb87927196f1f"
        }
    }

    buildTypes {
        release {
            // R8: تصغير وتحسين الكود + حذف الموارد غير المستخدمة (حجم أقل وفتح أسرع)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("top10")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }

    testOptions {
        // android.util.Log وأمثالها بترجع قيم افتراضية في اختبارات الـ JVM
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
        htmlReport = true
    }

    packaging {
        // المكتبات الأصلية (Xray / WireGuard) بتتفك على الجهاز زي ما المكتبتين متوقعين
        jniLibs { useLegacyPackaging = true }
    }
}

dependencies {
    // محرك Xray: ملف libv2ray.aar من مشروع AndroidLibXrayLite (بيتحمّل في app/libs — راجع الشرح)
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))

    // WireGuard الرسمية (GoBackend + VpnService)
    implementation("com.wireguard.android:tunnel:1.0.20230706")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.3")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    // اختبارات
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // تنفيذ حقيقي لـ org.json في اختبارات الـ JVM
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
