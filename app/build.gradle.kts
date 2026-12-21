import com.android.build.api.artifact.SingleArtifact
import groovy.json.JsonSlurper
import java.net.URI
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.GZIPInputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Absent for anyone who clones this repo without the release key — including
// F-Droid's build server, which signs the APK with its own key regardless.
// Release builds are simply left unsigned rather than failing the build.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val hasSigningConfig = keystorePropertiesFile.exists()
val keystoreProperties = Properties().apply {
    if (hasSigningConfig) load(keystorePropertiesFile.inputStream())
}

android {
    namespace = "com.dugcanlift.macrocalc"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.dugcanlift.macrocalc"
        // 26 is required by androidx.health.connect:connect-client. API 24/25
        // share is negligible in 2026, so this isn't a meaningful trade-off.
        minSdk = 26
        targetSdk = 37
        versionCode = 22
        versionName = "1.20"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasSigningConfig) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // A debug build installs as its own application id, so it sits alongside
        // a release install rather than replacing it — which matters here because
        // the release build is what people download from the site. It also means
        // the debug signing key can be named in the site's assetlinks.json against
        // `com.dugcanlift.macrocalc.debug` without ever being able to claim
        // dugcanlift.com links on behalf of the real app.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "app_name", "LIFT (debug)")
        }
        release {
            resValue("string", "app_name", "LIFT")
            // R8 shrinks and renames the release's code (Doug, 2026-12-03): it takes about 10 MB
            // off each APK. Nothing here reads JSON by reflection (org.json
            // by hand throughout), and Tesseract binds its native methods by name, which R8's
            // default rules keep. Debug builds are not shrunk, so CI's tests never see R8.
            optimization {
                enable = true
            }
            if (hasSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    // One APK per CPU type next to the universal one, a smaller download: MapLibre's
    // native library alone is ~10 MB per CPU type.
    // The universal APK is still the one the website links to. Every CPU type ships, photo
    // import's Tesseract included (Doug, 2026-12-03, over the ReciMe spec's ARM-only call 4), so
    // x86 Chromebooks keep working. No ndk abiFilters anywhere: beside these splits AGP still
    // builds the x86 APKs, but strips x86 from the universal one, which is the APK the website
    // links to (checked on AGP 9.5, 2026-12-03). PhotoImportTest pins it.
    // Not for an App Bundle: AGP will not split APKs beside R8's resource shrinking there
    // (issuetracker 402800800), and Play splits a bundle by CPU type itself. So a run that names a
    // bundle task builds without splits, and the APKs and the bundle are two Gradle runs.
    val taskNames = gradle.startParameter.taskNames.map { it.substringAfterLast(':') }
    val buildingBundle = taskNames.any { it.startsWith("bundle") }
    check(!buildingBundle || taskNames.none { it.startsWith("assemble") }) {
        "Build the APKs and the App Bundle in two Gradle runs, not one (see splits in app/build.gradle.kts)."
    }
    splits {
        abi {
            isEnable = !buildingBundle
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
    // The dependency list AGP embeds in an APK is encrypted with a Google key, so
    // F-Droid can't read it and rejects it. Play still gets it in
    // the App Bundle.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions {
        // Compose UI tests under Robolectric need the app's merged resources and manifest
        // (Material 3's strings; the test manifest's ComponentActivity): MoveWithoutDraggingTest.
        unitTests.isIncludeAndroidResources = true
    }
    buildFeatures {
        compose = true
        // Each build type sets its own app_name, so the launcher shows which is which.
        resValues = true
    }
    androidResources {
        // Writes the locale list Android 13+ reads for the per-app language
        // setting (Settings > Apps > LIFT > Language) from res/values-*.
        // res/resources.properties names what the unqualified values/ folder is.
        generateLocaleConfig = true
    }
    lint {
        // Every on-screen string has a Spanish entry, or the build fails. This
        // is the check that every key in values/ has one in values-es/.
        error += "MissingTranslation"
    }
}

// LocationPermissionsManifestTest reads the source manifest directly, so a
// manifest-only change has to make the unit tests out of date. RoadFoodTest
// reads the Road Food assets the same way (the debug fixture, and the real
// file once it is in main), so an asset-only change reruns it too.
//
// The include is "road-food*", not "road-food*.json", because road-food.sha256
// is read by RoadFoodTest as well. Pinning the JSON but not the hash would let
// a checksum-only change -- someone copying the kit's new hash across without
// the file, which is exactly the half-done copy this pair exists to catch --
// come back up to date from the cache without the test ever running.
// RecipeCatalogTest reads recipes.json and recipes.sha256 the same way, for the
// same reason, and RecipeLinkTest bookmarklets.json and bookmarklets.sha256.
tasks.withType<Test>().configureEach {
    inputs.file("src/main/AndroidManifest.xml")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(fileTree("src/main/assets") { include("road-food*", "recipes*", "bookmarklets*", "splits*", "exercises*") }, fileTree("src/debug/assets"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

// The barcode database: USDA's branded foods, about 47 MB, in no git repository. `branded-foods.json`
// is a verbatim copy of dugcanlift-kit's manifest; this task fetches the release asset it names,
// checks the gzip's and then the database's sha256, and fails rather than ship anything else. The
// download is cached by file name, which carries the release, so a cache never serves a stale one.
// This is build infrastructure: the app itself asks nobody for anything.
abstract class FetchBrandedFoods : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @get:Internal
    abstract val cacheDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun fetch() {
        val named = manifest.get().asFile
        val json = JsonSlurper().parse(named) as Map<*, *>
        val gz = json["gz"] as Map<*, *>
        val db = json["db"] as Map<*, *>
        val cached = cacheDirectory.get().asFile.resolve(gz["file"] as String)
        if (!cached.isFile || sha256(cached) != gz["sha256"]) {
            cached.parentFile.mkdirs()
            val partial = File.createTempFile("download", ".part", cached.parentFile)
            try {
                URI(json["url"] as String).toURL().openStream().use { input ->
                    partial.outputStream().use { input.copyTo(it) }
                }
                check(sha256(partial) == gz["sha256"]) {
                    "The download does not match gz.sha256 in ${named.path}"
                }
                partial.copyTo(cached, overwrite = true)
            } finally {
                partial.delete()
            }
        }
        val out = outputDirectory.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        val database = out.resolve("branded-foods.db")
        GZIPInputStream(cached.inputStream()).use { input -> database.outputStream().use { input.copyTo(it) } }
        check(sha256(database) == db["sha256"]) { "The database does not match db.sha256 in ${named.path}" }
        named.copyTo(out.resolve("branded-foods.json"))
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

val fetchBrandedFoods = tasks.register<FetchBrandedFoods>("fetchBrandedFoods") {
    manifest.set(layout.projectDirectory.file("branded-foods.json"))
    cacheDirectory.set(File(gradle.gradleUserHomeDir, "caches/branded-foods"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(fetchBrandedFoods, FetchBrandedFoods::outputDirectory)
    }
}

// PermissionsPinTest pins the release APK's permissions to the privacy page. It reads the release
// variant's MERGED manifest -- this app's own plus every library's, which is what an installed APK
// declares -- rather than src/main's, so a dependency that adds a permission is caught too. The
// file is an input of every unit test task, which makes testDebugUnitTest run
// processReleaseManifest first and rerun when a dependency bump changes the merged result.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val merged = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        tasks.withType<Test>().configureEach {
            inputs.file(merged).withPropertyName("releaseMergedManifest").withPathSensitivity(PathSensitivity.NONE)
            jvmArgumentProviders.add(CommandLineArgumentProvider {
                listOf("-DreleaseMergedManifest=${merged.get().asFile.absolutePath}")
            })
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    testImplementation("org.json:json:20261213")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // Declared explicitly rather than relying on it resolving transitively —
    // androidx.lifecycle.compose.LocalLifecycleOwner (used by
    // OutdoorRecordingScreen's permission-refresh lifecycle observer) comes
    // from this artifact, not lifecycle-runtime-ktx.
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.health.connect.client)
    constraints {
        // Health Connect 1.1.0 brings Guava 31.1, which has two temp-directory
        // advisories (CVE-2020-8908, CVE-2023-2976) fixed in 32.0.0. LIFT never
        // calls Guava itself; this only raises the version Health Connect gets.
        implementation(libs.guava) {
            because("Guava before 32.0.0: CVE-2020-8908, CVE-2023-2976")
        }
    }
    // Two published modules, each by its own JitPack coordinate (the repo-level one is an
    // aggregate that pulls both). :liftmap brings MapLibre and draws the run map from streets the
    // person downloaded; see CLAUDE.md "Street maps".
    // An exact release tag, never a branch or SNAPSHOT. 1.17.0 is the release with the `words:`
    // arguments that put the shared English text in Spanish; liftmap's own words date from 1.16.0.
    implementation("com.github.dougray.dugcanlift-kit-android:liftcore:1.17.0")
    // Photo import: Tesseract on the phone, the kit's :liftocr (Tesseract4Android from Maven Central,
    // English data bundled). No ML Kit, no Play services, no request. Pinned with liftcore.
    implementation("com.github.dougray.dugcanlift-kit-android:liftocr:1.17.0")
    implementation("com.github.dougray.dugcanlift-kit-android:liftmap:1.17.0")
    // LIFT Link's protocol layer, shared byte-for-byte with the Wear OS app. Pure JVM, no
    // dependencies of its own. See CLAUDE.md "LIFT Link".
    implementation(project(":link"))
    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    // Compose UI tests under Robolectric, so CI runs them: Move without a drag (MoveWithoutDraggingTest).
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}