import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
    sourceSets {
        main {
            kotlin.srcDir("../app/src/shared/java")
        }
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation("top.yukonga.miuix.kmp:miuix-ui-desktop:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-preference-desktop:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-desktop:0.9.5-rc06")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("org.json:json:20250517")
}

tasks.register<JavaExec>("renderScreenshots") {
    group = "verification"
    description = "Render real Miuix screens offscreen to PNG for visual review"
    mainClass.set("ScreenshotsKt")
    classpath = sourceSets.main.get().runtimeClasspath
    workingDir = rootProject.projectDir
    args("dist/screenshots")
    systemProperty("java.awt.headless", "true")
    systemProperty("skiko.renderApi", "SOFTWARE")
    jvmArgs("-Xmx1500m")
}