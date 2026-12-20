import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 签名配置按优先级读取：环境变量 YORU_KEYSTORE_PROPS、../release-signing/keystore.properties、local.properties；
// 均未配置时 release 自动回退到 debug 签名，方便本地直接编译验证。
fun yoruProp(name: String): String? {
    val sources = buildList {
        System.getenv("YORU_KEYSTORE_PROPS")?.takeIf { it.isNotBlank() }?.let { add(file(it)) }
        add(rootProject.file("../release-signing/keystore.properties"))
        add(rootProject.file("local.properties"))
    }
    sources.forEach { source ->
        if (!source.exists()) return@forEach
        val props = Properties()
        source.inputStream().use { props.load(it) }
        props.getProperty(name)?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return findProperty(name)?.toString()?.takeIf { it.isNotBlank() }
}

val releaseKeystoreAvailable = yoruProp("YORU_STORE_FILE") != null

android {
    namespace = "com.xichen.yoru"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.xichen.yoru"
        minSdk = 24
        targetSdk = 37
        versionCode = 161
        versionName = "1.1.0"
    }

    signingConfigs {
        if (releaseKeystoreAvailable) {
            create("yoruRelease") {
                storeFile = file(yoruProp("YORU_STORE_FILE")!!)
                storePassword = yoruProp("YORU_STORE_PASSWORD")
                keyAlias = yoruProp("YORU_KEY_ALIAS")
                keyPassword = yoruProp("YORU_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (releaseKeystoreAvailable) {
                signingConfigs.getByName("yoruRelease")
            } else {
                // 没配 keystore 时用 debug 钥匙签，保证本地 assembleRelease 仍可安装验证；
                // 正式发布必须在 local.properties 里填自己的 keystore。
                signingConfigs.getByName("debug")
            }
        }
    }

    testOptions {
        unitTests {
            // Media3 的 PlaybackException 会读 SystemClock；单测里让这类 Android API 返回默认值。
            isReturnDefaultValues = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/INDEX.LIST"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmToolchain(21)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-process:2.11.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.compose.material3:material3:1.5.0-alpha29")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")

    implementation("com.google.code.gson:gson:2.14.0")

    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    // FFmpeg 软解兜底：MPEG-2 视频与 AC-3/E-AC-3/DTS/MP2 音轨（广播录制 TS 常见）。
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1")

    implementation("io.coil-kt.coil3:coil-compose:3.6.3")

    // 压缩包漫画（W1）：vendor Mihon core/archive。坐标取自 mihonapp/mihon main 分支
    // gradle/libs.versions.toml（archive = "1.1.7"、jsoup = "1.24.1"），已核实 Maven Central 存在。
    // libarchive 提供 7z/RAR5 native 解码；jsoup 解析 EPUB OPF/spine。
    implementation("me.zhanghai.android.libarchive:library:1.1.7")
    implementation("org.jsoup:jsoup:1.24.1")

    // SMB2/3
    implementation("com.hierynomus:smbj:0.15.0")
    implementation("eu.agno3.jcifs:jcifs-ng:2.1.10")
    implementation("org.slf4j:slf4j-nop:1.7.36")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    testImplementation("junit:junit:4.13.2")
}
