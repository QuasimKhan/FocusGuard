import java.io.DataOutputStream
import java.util.zip.CRC32

plugins {
    id("com.google.devtools.ksp") version "2.0.21-1.0.28"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21"
    id("com.android.application") version "8.7.2"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

fun releaseValue(name: String): String? =
    providers.gradleProperty(name).orNull?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }

val releaseStoreFile = releaseValue("RELEASE_STORE_FILE")
val releaseStorePassword = releaseValue("RELEASE_STORE_PASSWORD")
val releaseKeyAlias = releaseValue("RELEASE_KEY_ALIAS")
val releaseKeyPassword = releaseValue("RELEASE_KEY_PASSWORD")
val releaseSigningValues = linkedMapOf(
    "RELEASE_STORE_FILE" to releaseStoreFile,
    "RELEASE_STORE_PASSWORD" to releaseStorePassword,
    "RELEASE_KEY_ALIAS" to releaseKeyAlias,
    "RELEASE_KEY_PASSWORD" to releaseKeyPassword
)
val missingReleaseSigningValues = releaseSigningValues.filterValues { it.isNullOrBlank() }.keys
val releaseBuildRequested = gradle.startParameter.taskNames.any {
    it.substringAfterLast(':').contains("release", ignoreCase = true)
}
if (releaseBuildRequested && missingReleaseSigningValues.isNotEmpty()) {
    throw GradleException(
        "Release signing configuration is missing: ${missingReleaseSigningValues.joinToString()}. " +
            "Supply these as Gradle properties or environment variables; debug builds do not require them."
    )
}
if (releaseBuildRequested && releaseStoreFile != null && !rootProject.file(releaseStoreFile).isFile) {
    throw GradleException("Release keystore file configured by RELEASE_STORE_FILE does not exist.")
}

android {
    namespace = "com.focusguard.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.focusguard.app"
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        targetSdk = 35
        versionCode = 20000
        versionName = "2.0.0"
    }

    signingConfigs {
        create("release") {
            if (missingReleaseSigningValues.isEmpty()) {
                storeFile = rootProject.file(requireNotNull(releaseStoreFile))
                storePassword = requireNotNull(releaseStorePassword)
                keyAlias = requireNotNull(releaseKeyAlias)
                keyPassword = requireNotNull(releaseKeyPassword)
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // Only the generated index belongs in the APK. Keep the editable list in source control.
    androidResources.ignoreAssetsPatterns.add("blocked_domains.txt")

    packaging.jniLibs.keepDebugSymbols += "**/libandroidx.graphics.path.so"

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

@CacheableTask
abstract class CompileDomainIndex : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val source: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun compile() {
        val hosts = source.get().asFile.useLines { lines ->
            lines.map { it.trim().lowercase() }
                .filter { it.isNotEmpty() && !it.startsWith('#') }
                .map { it.removePrefix("www.").trimEnd('.') }
                .onEach { host ->
                    require(host.length in 1..253 && host.all { it.code in 33..126 }) {
                        "Use ASCII hostnames (punycode for international domains) in blocked_domains.txt"
                    }
                }.toHashSet()
        }
        // The matcher walks parents but never tests a bare TLD.
        val keys = hosts.filter { host ->
            var dot = host.indexOf('.')
            while (dot >= 0 && host.indexOf('.', dot + 1) >= 0) {
                if (host.substring(dot + 1) in hosts) return@filter false
                dot = host.indexOf('.', dot + 1)
            }
            true
        }.sorted()
        require(keys.isNotEmpty())
        val lengths = ByteArray(keys.size) { keys[it].length.toByte() }
        val bytes = keys.joinToString("").toByteArray(Charsets.US_ASCII)
        val checksum = CRC32().apply { update(lengths); update(bytes) }
        val target = output.file("domains.idx").get().asFile
        target.parentFile.mkdirs()
        DataOutputStream(target.outputStream().buffered()).use { out ->
            out.writeInt(0x46474431) // FGD1
            out.writeInt(keys.size)
            out.writeInt(bytes.size)
            out.writeInt(checksum.value.toInt())
            out.write(lengths)
            out.write(bytes)
        }
    }
}

androidComponents.onVariants { variant ->
    val index = tasks.register<CompileDomainIndex>("compile${variant.name.replaceFirstChar { it.uppercase() }}DomainIndex") {
        source.set(layout.projectDirectory.file("src/main/assets/blocked_domains.txt"))
    }
    variant.sources.assets?.addGeneratedSourceDirectory(index, CompileDomainIndex::output)
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-splashscreen:1.0.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.6.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
}
