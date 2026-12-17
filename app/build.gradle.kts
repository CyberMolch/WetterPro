import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.roborazzi)
}

// ---------------------------------------------------------------------------
// Versionierung. Bei JEDEM Release: versionCode +1, versionName anpassen.
// Application-ID und Signaturschlüssel dürfen sich NIE ändern.
// Für Tests überschreibbar: -PwpVersionCode=… -PwpVersionName=…
// ---------------------------------------------------------------------------
val wpVersionCode = (findProperty("wpVersionCode") as String?)?.toInt() ?: 5
val wpVersionName = (findProperty("wpVersionName") as String?) ?: "1.2.0-test2"

// ---------------------------------------------------------------------------
// Release-Signatur. Suchreihenfolge:
//  1. Datei aus der Umgebungsvariable WETTERPRO_KEYSTORE_PROPERTIES
//  2. ../WetterPro-signing/keystore.properties (Ordner NEBEN dem Projekt)
//  3. Umgebungsvariablen WETTERPRO_KEYSTORE_FILE, _PASSWORD, _ALIAS
// Es wird niemals automatisch ein Schlüssel erzeugt und niemals mit dem
// Debug-Schlüssel signiert. Fehlt der Schlüssel, bricht der Release-Build ab.
// ---------------------------------------------------------------------------
val signingFile = System.getenv("WETTERPRO_KEYSTORE_PROPERTIES")?.let(::File)
    ?: rootProject.file("../WetterPro-signing/keystore.properties")
val signingProps = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }
val ksFile: File? = signingProps.getProperty("storeFile")?.let { f ->
    File(f).takeIf { it.isAbsolute } ?: File(signingFile.parentFile, f)
} ?: System.getenv("WETTERPRO_KEYSTORE_FILE")?.let(::File)
val ksPassword: String? = signingProps.getProperty("storePassword") ?: System.getenv("WETTERPRO_KEYSTORE_PASSWORD")
val ksAlias: String = signingProps.getProperty("keyAlias") ?: System.getenv("WETTERPRO_KEYSTORE_ALIAS") ?: "wetterpro"
val hasReleaseKey = ksFile?.exists() == true && !ksPassword.isNullOrBlank()

android {
    namespace = "de.wetterpro.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.wetterpro.android"
        minSdk = 29
        targetSdk = 36
        versionCode = wpVersionCode
        versionName = wpVersionName
        // Pflichtangabe laut Nutzungsbedingungen von MET Norway (identifizierbarer User-Agent)
        buildConfigField("String", "CONTACT", "\"github.com/CyberMolch/WetterPro\"")
        buildConfigField("String", "UPDATE_URL", "\"${(findProperty("wpUpdateUrl") as String?) ?: "https://raw.githubusercontent.com/CyberMolch/WetterPro/updates/update.json"}\"")
        buildConfigField("String", "PROJECT_URL", "\"https://github.com/CyberMolch/WetterPro\"")
    }
    androidResources { localeFilters += listOf("de") }

    signingConfigs {
        if (hasReleaseKey) create("release") {
            storeFile = ksFile
            storeType = "PKCS12"
            storePassword = ksPassword
            keyAlias = ksAlias
            keyPassword = ksPassword
            enableV1Signing = false
            enableV2Signing = true
            enableV3Signing = true
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else null
        }
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-debug" }
    }
    // Eine universelle APK, keine Splits
    splits { abi { isEnable = false }; density { isEnable = false } }
    bundle { language { enableSplit = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.kotlin_module", "/META-INF/*.version", "DebugProbesKt.bin") }
    dependenciesInfo { includeInApk = false }
    testOptions { unitTests { isIncludeAndroidResources = true; isReturnDefaultValues = true
        all { t ->
            t.maxHeapSize = "2g"
            t.systemProperty("robolectric.graphicsMode", "NATIVE")
            t.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            listOf("https.proxyHost", "https.proxyPort", "javax.net.ssl.trustStore").forEach { k -> System.getProperty(k)?.let { v -> t.systemProperty(k, v) } }
            System.getenv("WP_LIVE")?.let { v -> t.environment("WP_LIVE", v) }
        } } }
    sourceSets.getByName("test").assets.srcDir("$projectDir/schemas")
    lint { abortOnError = true; checkReleaseBuilds = true; disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi", "IconLauncherShape") }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    optIn.addAll("androidx.compose.material3.ExperimentalMaterial3Api", "kotlinx.serialization.ExperimentalSerializationApi", "androidx.compose.foundation.layout.ExperimentalLayoutApi") } }

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(libs.core.ktx); implementation(libs.core.splash); implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose); implementation(libs.lifecycle.viewmodel.compose); implementation(libs.navigation.compose)
    implementation(libs.datastore); implementation(libs.work); implementation(libs.glance)
    implementation(libs.room.runtime); implementation(libs.room.ktx); ksp(libs.room.compiler)
    implementation(platform(libs.compose.bom)); implementation(libs.compose.ui); implementation(libs.compose.foundation); implementation(libs.compose.material3)
    implementation(libs.retrofit); implementation(libs.retrofit.serialization); implementation(libs.okhttp)
    implementation(libs.serialization.json); implementation(libs.coroutines.android)

    testImplementation(libs.junit); testImplementation(libs.coroutines.test); testImplementation(libs.robolectric); testImplementation(libs.test.core)
    testImplementation(platform(libs.compose.bom)); testImplementation(libs.compose.test); testImplementation(libs.room.testing)
    testImplementation(libs.roborazzi); testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.compose.test.manifest)
}

/** Baut, prüft und benennt die Auslieferungs-APK: dist/WetterPro-<Version>-release.apk */
tasks.register<Copy>("exportRelease") {
    group = "distribution"
    dependsOn("assembleRelease")
    from(layout.buildDirectory.dir("outputs/apk/release")) { include("app-release.apk") }
    rename { "WetterPro-$wpVersionName-release.apk" }
    into(rootProject.layout.projectDirectory.dir("dist"))
    outputs.upToDateWhen { false }
}
gradle.taskGraph.whenReady {
    if (!hasReleaseKey && allTasks.any { it.name == "exportRelease" }) throw GradleException(
        "Release-Schlüssel nicht gefunden. Lege WetterPro-Release.p12 und keystore.properties in ../WetterPro-signing/ ab (siehe README). " +
        "Es wird absichtlich KEIN neuer Schlüssel erzeugt: Mit einem anderen Schlüssel lässt sich die installierte App nicht aktualisieren.")
}
