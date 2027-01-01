import java.io.File
import java.security.KeyStore
import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// 签名凭据：CI 通过环境变量注入（GitHub Actions secrets），本地可用 local.properties。
// 环境变量优先于 local.properties；都未配置时 release 构建会明确失败，不降级到 debug 签名。
// 支持两种路径：UM_KEYSTORE_BASE64（keystore 文件 Base64，解码到 build/ 下）或 UM_KEYSTORE_PATH。
val envKeystoreBase64: String? = System.getenv("UM_KEYSTORE_BASE64")?.trim()?.takeIf { it.isNotEmpty() }
val envKeystorePath: String? = System.getenv("UM_KEYSTORE_PATH")?.trim()?.takeIf { it.isNotEmpty() }
val envKeystoreAlias: String? = System.getenv("UM_KEYSTORE_ALIAS")?.trim()?.takeIf { it.isNotEmpty() }
val envStorePassword: String? = System.getenv("UM_KEYSTORE_STORE_PASSWORD")
val envKeyPassword: String? = System.getenv("UM_KEYSTORE_KEY_PASSWORD")

var keystoreDecodeError: String? = null
val decodedKeystore: File? = envKeystoreBase64?.let { raw ->
    val bytes = runCatching {
        Base64.getDecoder().decode(raw.filterNot { it.isWhitespace() })
    }.getOrElse { e ->
        keystoreDecodeError = "UM_KEYSTORE_BASE64 不是有效的 Base64：${e.message}"
        null
    }
    if (bytes == null) {
        null
    } else {
        val out = layout.buildDirectory.file("keystore/release.jks").get().asFile
        out.parentFile.mkdirs()
        out.writeBytes(bytes)
        out
    }
}

val keystoreFile: File? = decodedKeystore
    ?: envKeystorePath?.let { file(it) }
    ?: localProps.getProperty("keystore.path")?.takeIf { it.isNotBlank() }?.let { file(it) }
val keystoreAlias: String? = (envKeystoreAlias ?: localProps.getProperty("keystore.alias"))
    ?.takeIf { it.isNotBlank() }
val keystoreStorePassword: String? = (envStorePassword ?: localProps.getProperty("keystore.storePassword"))
    ?.takeIf { it.isNotBlank() }
val keystoreKeyPassword: String? = (envKeyPassword ?: localProps.getProperty("keystore.keyPassword"))
    ?.takeIf { it.isNotBlank() }
val hasReleaseSigning = keystoreFile != null &&
    keystoreAlias != null &&
    keystoreStorePassword != null &&
    keystoreKeyPassword != null
val missingSigningFields = buildList {
    if (keystoreFile == null) add("keystore")
    if (keystoreAlias == null) add("alias")
    if (keystoreStorePassword == null) add("storePassword")
    if (keystoreKeyPassword == null) add("keyPassword")
}

// PKCS12 keystore 的 keyPassword 通常与 storePassword 相同；
// 若填写的 keyPassword 无法读取私钥，就用 storePassword 再试一次，避免误填导致发布失败。
// 两者都失败时保留原值，由 Gradle 报出明确错误。
val effectiveKeyPassword: String? = if (
    keystoreFile != null && keystoreAlias != null &&
    keystoreStorePassword != null && keystoreKeyPassword != null
) {
    runCatching {
        val ks = KeyStore.getInstance(keystoreFile, keystoreStorePassword.toCharArray())
        if (ks.getKey(keystoreAlias, keystoreKeyPassword.toCharArray()) != null) {
            keystoreKeyPassword
        } else {
            keystoreStorePassword
        }
    }.getOrDefault(keystoreKeyPassword)
} else {
    keystoreKeyPassword
}

android {
    namespace = "com.um.decrypt"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.um.decrypt"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"
    }

    sourceSets {
        getByName("main") {
            assets.srcDir(layout.buildDirectory.dir("generated/assets/changelog"))
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = keystoreFile
                storePassword = keystoreStorePassword
                keyAlias = keystoreAlias
                keyPassword = effectiveKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// 把仓库根的 CHANGELOG.md 同步进 APK assets，供「关于」页展示当前版本更新日志。
val copyChangelog by tasks.registering(Copy::class) {
    from(rootProject.file("CHANGELOG.md"))
    into(layout.buildDirectory.dir("generated/assets/changelog"))
}
tasks.configureEach {
    if (name == "mergeDebugAssets" || name == "mergeReleaseAssets" ||
        name.contains("lintVital", ignoreCase = true)
    ) {
        dependsOn(copyChangelog)
    }
}

// PRD 附录 A：release 必须用自建 keystore，缺配置时明确失败，绝不静默降级到 debug 签名。
tasks.configureEach {
    if (name == "assembleRelease" || name == "bundleRelease") {
        doFirst {
            if (!hasReleaseSigning) {
                val hint = "缺少 release 签名配置。CI 请在仓库 Settings → Secrets and variables → Actions 配置 " +
                    "KEYSTORE_BASE64 / KEYSTORE_ALIAS / KEYSTORE_STORE_PASSWORD / KEYSTORE_KEY_PASSWORD；" +
                    "本地请在 local.properties 提供 keystore.path / keystore.alias / keystore.storePassword / " +
                    "keystore.keyPassword（见 docs/prd/um-android.md 附录 A）。当前缺失：${missingSigningFields.joinToString()}。"
                throw GradleException(listOfNotNull(keystoreDecodeError, hint).joinToString(" "))
            }
            val file = keystoreFile
            if (file == null || !file.exists()) {
                throw GradleException("release keystore 文件不存在：${keystoreFile?.absolutePath}")
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
}
