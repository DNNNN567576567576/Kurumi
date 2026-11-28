import java.util.Properties
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// OAuth client credentials come from the git-ignored root local.properties (never printed/committed).
val oauthProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use { load(it) }
}
val oauthClientId = oauthProps.getProperty("desktopOAuthClientId").orEmpty().trim()
val oauthClientSecret = oauthProps.getProperty("desktopOAuthClientSecret").orEmpty().trim()
val oauthGenDir = layout.buildDirectory.dir("generated/oauth")
val generateOAuthConfig = tasks.register("generateOAuthConfig") {
    inputs.property("id", oauthClientId)
    inputs.property("secret", oauthClientSecret)
    outputs.dir(oauthGenDir)
    doLast {
        fun lit(v: String) = v.filter { it.isLetterOrDigit() || it in "-_.~:/@+=" }
        val f = oauthGenDir.get().file("app/kurumi/desktop/auth/OAuthConfig.kt").asFile
        f.parentFile.mkdirs()
        f.writeText(
            """
            package app.kurumi.desktop.auth

            // GENERATED from local.properties by desktop/build.gradle.kts
            internal object OAuthConfig {
                const val CLIENT_ID = "${lit(oauthClientId)}"
                const val CLIENT_SECRET = "${lit(oauthClientSecret)}"
            }
            """.trimIndent(),
        )
    }
}
kotlin.sourceSets.named("main") { kotlin.srcDir(generateOAuthConfig.map { oauthGenDir }) }

dependencies {
    implementation(project(":core"))
    implementation(project(":ui"))

    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.vlcj)
    implementation(libs.coil3.compose)
    implementation(libs.coil3.network.ktor3)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
    application {
        mainClass = "app.kurumi.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Kurumi"
            packageVersion = "1.0.0"
            description = "Kurumi — your Google Drive movie and TV library"
            vendor = "Kurumi"
            // Over-include: suggestRuntimeModules misses reflective/ServiceLoader users (TLS EC, DNS, JDBC-ish libs).
            modules(
                "java.instrument", "java.management", "java.net.http", "java.prefs", "java.desktop",
                "java.naming", "java.sql", "jdk.httpserver", "jdk.unsupported", "jdk.crypto.ec",
                "jdk.crypto.cryptoki", "java.security.jgss", "java.xml",
            )
            windows {
                menuGroup = "Kurumi"
                shortcut = true
                menu = true
                perUserInstall = true
                dirChooser = true
                // Fixed forever so new versions upgrade in place.
                upgradeUuid = "7d3b6c1e-4f2a-4a8e-9b5d-2c1f0e8a6b37"
                iconFile.set(project.file("icons/kurumi.ico"))
            }
        }
    }
}
