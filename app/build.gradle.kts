import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

/**
 * Release signing. Every release must be signed with the same key, or Android refuses to
 * update the app and users would have to uninstall (losing their games). The key comes from
 * environment variables in CI, or from a git-ignored keystore.properties file locally.
 */
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(env: String, prop: String): String? =
    providers.environmentVariable(env).orNull?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(prop)
val releaseStoreFile = signingValue("RELEASE_KEYSTORE_FILE", "storeFile")
val hasReleaseKey = releaseStoreFile != null && file(releaseStoreFile).exists()

/** CI passes these from the tag (v1.2.3 → 10203); local builds use the defaults. */
val appVersionCode = providers.environmentVariable("VERSION_CODE").orNull?.toIntOrNull() ?: 1
val appVersionName = providers.environmentVariable("VERSION_NAME").orNull ?: "1.0.0-dev"

/** Stockfish network that matches the vendored source (see src/main/cpp/stockfish/src/evaluate.h). */
val nnueName = "nn-1a298aa575a0.nnue"
val nnueSha256 = "1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2"
val nnueSize = 98511183L
/** The GitHub pre-release that hosts the network; the app downloads it from there once. */
val nnueTag = "net-${nnueName.removePrefix("nn-").removeSuffix(".nnue")}"

abstract class FetchNnueTask : DefaultTask() {
    @get:Input abstract val netName: Property<String>
    @get:Internal abstract val cacheDir: DirectoryProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun fetch() {
        val name = netName.get()
        val cached = cacheDir.get().file(name).asFile
        fun valid(f: File): Boolean {
            if (!f.isFile) return false
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { input ->
                val buf = ByteArray(1 shl 16)
                while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            return name == "nn-${hex.take(12)}.nnue"
        }
        if (!valid(cached)) {
            cached.parentFile.mkdirs()
            logger.lifecycle("Downloading Stockfish network $name")
            URI("https://tests.stockfishchess.org/api/nn/$name").toURL().openStream().use { input ->
                cached.outputStream().use { input.copyTo(it) }
            }
            check(valid(cached)) { "Downloaded $name failed its SHA-256 check" }
        }
        val outDir = outputDir.get().asFile
        outDir.deleteRecursively()
        outDir.mkdirs()
        cached.copyTo(File(outDir, name), overwrite = true)
    }
}

val fetchNnue = tasks.register<FetchNnueTask>("fetchNnue") {
    netName.set(nnueName)
    cacheDir.set(rootProject.layout.projectDirectory.dir(".nnue-cache"))
    outputDir.set(layout.buildDirectory.dir("nnue"))
}

android {
    namespace = "com.improvechess"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "com.improvechess"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "NNUE_NAME", "\"$nnueName\"")
        buildConfigField("String", "NNUE_SHA256", "\"$nnueSha256\"")
        buildConfigField("long", "NNUE_SIZE", "${nnueSize}L")
        buildConfigField("String", "NNUE_TAG", "\"$nnueTag\"")
        // GitHub repository whose releases the in-app updater checks.
        buildConfigField("String", "UPDATE_REPO", "\"ttttima/ImproveChess\"")
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_static")
                targets += "stockfish"
            }
        }
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = signingValue("RELEASE_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("RELEASE_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("RELEASE_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the release key (local builds), fall back to the debug key so the APK still
            // installs for testing. CI refuses to publish a release without the real key.
            signingConfig = signingConfigs.getByName(if (hasReleaseKey) "release" else "debug")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // Stockfish is an executable packaged as libstockfish.so: it must be extracted to disk.
        jniLibs { useLegacyPackaging = true }
    }

    androidResources {
        noCompress += "nnue"
        // Only the app's own languages, so library texts never show in a fourth one.
        localeFilters += listOf("en", "pl", "ru")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

// The network is not packed into the APK (it would make every update ~100 MB); the app
// downloads it once. `fetchNnue` still caches it locally so scripts/release.sh can host it.
tasks.register("printNnue") {
    val line = "$nnueName $nnueTag $nnueSize"
    doLast { println(line) }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.chesslib)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.kotlinx.coroutines.test)
}
