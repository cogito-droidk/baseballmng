import java.time.LocalDate
import java.time.ZoneId

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.detekt)
  alias(libs.plugins.kover)
}

val appVersionName: String = providers.gradleProperty("appVersionName")
    .orNull
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: "1.2.2"

val derivedVersionCode: Int = run {
    val parts = appVersionName.substringBefore("-").split(".")
    require(parts.size == 3) {
        "appVersionName must follow X.Y.Z format, but was '$appVersionName'"
    }
    val major = parts[0].toIntOrNull()
    val minor = parts[1].toIntOrNull()
    val patch = parts[2].toIntOrNull()
    require(major != null && minor != null && patch != null && major >= 0 && minor in 0..99 && patch in 0..99) {
        "appVersionName must follow X.Y.Z (0 <= Y,Z <= 99), but was '$appVersionName'"
    }
    val code = major * 10000 + minor * 100 + patch
    require(code > 0) { "Derived versionCode must be > 0, but was $code for '$appVersionName'" }
    code
}

val resolvedVersionCode: Int = providers.gradleProperty("appVersionCode")
    .orNull
    ?.trim()
    ?.toIntOrNull()
    ?.takeIf { it > 0 }
    ?: derivedVersionCode

val isReleaseBuildRequested: Boolean = gradle.startParameter.taskNames.any {
    it.contains("release", ignoreCase = true)
}

val buildDateJst: String = if (isReleaseBuildRequested) {
    LocalDate.now(ZoneId.of("Asia/Tokyo")).toString()
} else {
    "dev"
}

val gitRevision: String = if (isReleaseBuildRequested) {
    runCatching {
        val execResult = providers.exec {
            commandLine("git", "rev-parse", "--short", "HEAD")
            isIgnoreExitValue = true
        }
        execResult.standardOutput.asText.orNull?.trim().orEmpty()
    }.getOrDefault("").ifBlank { "unknown" }
} else {
    "unknown"
}

android {
    namespace = "com.example.baseballscoresheet"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    val devAbi = providers.gradleProperty("devAbi").orNull
    val isBundleTask = gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }
    val includeUniversalApk = providers.gradleProperty("includeUniversalApk").orNull?.toBooleanStrictOrNull() ?: false

    defaultConfig {
        applicationId = "com.cogitodroidk.bebomane"
        minSdk = 24
        targetSdk = 36
        versionCode = resolvedVersionCode
        versionName = appVersionName
        val repoOwner = "cogito-droidk"
        val repoName = "baseballmng"
        buildConfigField("String", "BUILD_DATE", "\"dev\"")
        buildConfigField("String", "GIT_REVISION", "\"unknown\"")
        buildConfigField("String", "VERSION_CHECK_URL", "\"https://$repoOwner.github.io/$repoName/version.json\"")
        buildConfigField("String", "RELEASES_URL", "\"https://github.com/$repoOwner/$repoName/releases/latest\"")
        buildConfigField("String", "ALLOWED_RELEASE_URL_PREFIX", "\"https://github.com/$repoOwner/$repoName/\"")

        if (!devAbi.isNullOrBlank()) {
            ndk {
                abiFilters += devAbi.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            }
        }
    }

    splits {
        abi {
            isEnable = devAbi.isNullOrBlank() && !isBundleTask
            reset()
            include("arm64-v8a")
            isUniversalApk = includeUniversalApk
        }
    }

    val releaseKeystorePath = providers.environmentVariable("RELEASE_KEYSTORE_PATH").orNull
    val releaseStorePassword = providers.environmentVariable("RELEASE_STORE_PASSWORD").orNull
    val releaseKeyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").orNull
    val releaseKeyPassword = providers.environmentVariable("RELEASE_KEY_PASSWORD").orNull
    val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank()

    signingConfigs {
        getByName("debug") {
            val ciDebugKeystorePath = providers.environmentVariable("DEBUG_KEYSTORE_PATH").orNull
            if (!ciDebugKeystorePath.isNullOrBlank()) {
                storeFile = file(ciDebugKeystorePath)
            }
        }
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(releaseKeystorePath!!)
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
            buildConfigField("String", "BUILD_DATE", "\"$buildDateJst\"")
            buildConfigField("String", "GIT_REVISION", "\"$gitRevision\"")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
      compose = true
      aidl = false
      buildConfig = true
      shaders = false
    }

    packaging {
      resources {
        excludes += "/META-INF/{AL2.0,LGPL2.1}"
      }
    }

    lint {
      ignoreTestSources = true
      checkTestSources = false
      checkDependencies = false
      checkGeneratedSources = false
      checkReleaseBuilds = false
      htmlReport = false
      xmlReport = false
      sarifReport = false
      abortOnError = true
    }

    testOptions {
        unitTests.all {
            it.systemProperty("fuzzScale", System.getProperty("fuzzScale") ?: "1")
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // Icons (extended アイコンは ui/icons/ へ実使用分のみ軽量抽出済み)
  implementation("androidx.compose.material:material-icons-core")

  // Kotlinx Serialization JSON
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

  // ML Kit 日本語OCR（相手スタメン表の写真自動取込用）
  implementation(libs.mlkit.text.recognition.japanese)

  // WebViewAssetLoader（野球ルール図解のオフラインローカルアセット配信用）
  implementation(libs.androidx.webkit)
}

// Compose Material Icons の KMP メタデータが Lint チェック用クラスパスで
// 不要な desktop アーティファクトを引く問題を回避する
configurations.configureEach {
  if (name.endsWith("LintChecksClasspath")) {
    exclude(group = "androidx.compose.material", module = "material-icons-core-desktop")
  }
}

detekt {
  buildUponDefaultConfig = true
  allRules = false
  config.setFrom(rootProject.file("config/detekt/detekt.yml"))
  baseline = file("detekt-baseline.xml")
  source.setFrom("src/main/java")
}

tasks.withType<dev.detekt.gradle.Detekt>().configureEach {
  exclude("**/ui/icons/**")
  reports {
    html.required.set(true)
    sarif.required.set(false)
    checkstyle.required.set(false)
    markdown.required.set(false)
  }
}

tasks.withType<dev.detekt.gradle.DetektCreateBaselineTask>().configureEach {
  exclude("**/ui/icons/**")
}

kover {
  reports {
    filters {
      excludes {
        classes(
          "*.BuildConfig",
          "*.R",
          "*.R$*",
          "*ComposableSingletons*",
          "com.example.baseballscoresheet.ui.icons.*"
        )
        annotatedBy("androidx.compose.ui.tooling.preview.Preview")
      }
    }
  }
}


