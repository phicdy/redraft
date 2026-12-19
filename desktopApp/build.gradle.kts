import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

// Release builds pass the version from the git tag (v1.2.3 → 1.2.3); local builds use 1.0.0.
// jpackage needs MAJOR.MINOR.PATCH with MAJOR > 0.
val appVersion: String = providers.environmentVariable("REDRAFT_VERSION").orElse("1.0.0").get()

dependencies {
    implementation(projects.shared.ui)
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
}

compose.desktop {
    application {
        mainClass = "com.phicdy.redraft.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "Redraft"
            packageVersion = appVersion
            description = "English writing assistant: translate, proofread and review"
            vendor = "phicdy"
            // JDK modules the bundled runtime needs beyond the defaults: Ktor's Java HTTP engine,
            // TLS with EC ciphers, and modules used by Room / DataStore / coroutines internals.
            modules("java.net.http", "jdk.crypto.ec", "java.sql", "jdk.unsupported")
            // Signing and notarization are configured with Gradle properties in the release workflow
            // (compose.desktop.mac.sign, ...signing.identity, ...notarization.*), so local builds stay unsigned.
            macOS {
                bundleID = "com.phicdy.redraft"
                iconFile.set(project.file("icons/icon.icns"))
                infoPlist {
                    // redraft://clipboard, redraft://run?text=..., redraft://open (see README).
                    extraKeysRawXml = """
                        <key>CFBundleURLTypes</key>
                        <array>
                            <dict>
                                <key>CFBundleURLName</key>
                                <string>com.phicdy.redraft</string>
                                <key>CFBundleURLSchemes</key>
                                <array>
                                    <string>redraft</string>
                                </array>
                            </dict>
                        </array>
                    """.trimIndent()
                }
            }
            linux {
                iconFile.set(project.file("icons/icon.png"))
            }
            windows {
                iconFile.set(project.file("icons/icon.ico"))
            }
        }
    }
}
