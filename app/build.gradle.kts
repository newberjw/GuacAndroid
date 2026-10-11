plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "dev.guacandroid"
    compileSdk = 37
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "dev.guacandroid"
        minSdk = 26
        targetSdk = 37
        versionCode = 15
        versionName = "1.0.3-input-trace"
        val projectUrl = providers.gradleProperty("projectUrl").orElse("").get()
        require(projectUrl.isEmpty() || projectUrl.matches(Regex("https://github\\.com/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")))
        buildConfigField("String", "PROJECT_URL", "\"$projectUrl\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    val releaseStore = providers.environmentVariable("GUAC_RELEASE_STORE").orNull
    if (releaseStore != null) signingConfigs.create("distribution") {
        storeFile = file(releaseStore)
        storePassword = providers.environmentVariable("GUAC_RELEASE_STORE_PASSWORD").get()
        keyAlias = providers.environmentVariable("GUAC_RELEASE_ALIAS").get()
        keyPassword = providers.environmentVariable("GUAC_RELEASE_KEY_PASSWORD").get()
    }
    buildTypes {
        getByName("debug") { versionNameSuffix = "-dev" }
        getByName("release") {
            isDebuggable = false
            // Keep the already-tested renderer and reflection behavior; shrinking can be a later milestone.
            isMinifyEnabled = false
            if (releaseStore != null) signingConfig = signingConfigs.getByName("distribution")
        }
        create("releaseCheck") {
            initWith(getByName("release"))
            applicationIdSuffix = ".releasecheck"
            matchingFallbacks += "release"
            val checkStore = providers.environmentVariable("GUAC_CHECK_STORE").orNull
            signingConfig = if (checkStore == null) signingConfigs.getByName("debug") else signingConfigs.create("verification") {
                storeFile = file(checkStore)
                storePassword = providers.environmentVariable("GUAC_CHECK_PASSWORD").get()
                keyAlias = "verification"
                keyPassword = storePassword
            }
        }
    }
    testBuildType = providers.gradleProperty("testBuildType").orElse("debug").get()
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}
dependencies {
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui:1.8.3")
    implementation("androidx.compose.ui:ui-tooling-preview:1.8.3")
    implementation("androidx.compose.material3:material3:1.3.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.purejava:tweetnacl-java:1.1.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}

tasks.register("releaseDependencyInventory") {
    doLast {
        val lines = configurations.getByName("releaseRuntimeClasspath").resolvedConfiguration.resolvedArtifacts
            .map { "${it.moduleVersion.id.group}:${it.moduleVersion.id.name}:${it.moduleVersion.id.version}" }.distinct().sorted()
        val output = layout.buildDirectory.file("reports/release-dependencies.txt").get().asFile
        output.parentFile.mkdirs(); output.writeText(lines.joinToString("\n") + "\n")
    }
}
