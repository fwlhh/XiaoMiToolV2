/*
 * Gradle build for XiaoMiTool V2.
 *
 * The original build relied on Gradle 6.5, jcenter() (shut down) and the
 * unmaintained org.openjfx.javafxplugin 0.0.9, which only ships x86_64 JavaFX
 * native libraries for macOS and therefore cannot start on Apple Silicon.
 * JavaFX is now declared as regular Maven dependencies with an explicit
 * platform classifier, so the build works on any JDK 17+ (macOS arm64/x64,
 * Linux, Windows) without the JavaFX Gradle plugin.
 */
plugins {
    java
    application
}

group = "com.xiaomitool"
version = "2.0.0"

repositories {
    flatDir {
        dirs("lib")
    }
    mavenCentral()
}

val javafxVersion = "17.0.10"

/**
 * Resolves the JavaFX native classifier for the OS/architecture the build runs on.
 * Can be overridden with -Pjavafx.platform=<classifier> (e.g. for cross builds).
 */
val javafxPlatform: String = project.findProperty("javafx.platform") as String?
    ?: run {
        val os = org.gradle.internal.os.OperatingSystem.current()
        val arch = System.getProperty("os.arch").toLowerCase()
        when {
            os.isMacOsX -> if (arch == "aarch64" || arch == "arm64") "mac-aarch64" else "mac"
            os.isWindows -> if (arch == "aarch64" || arch == "arm64") "win-aarch64" else "win"
            else -> if (arch == "aarch64" || arch == "arm64") "linux-aarch64" else "linux"
        }
    }

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

tasks.compileJava {
    options.encoding = "UTF-8"
}

sourceSets {
    main {
        resources {
            srcDir("src/main/java")
            includes.add("**/*.*")
        }
    }
}

dependencies {
    implementation(files("./lib/apktool_2.4.0.jar"))
    implementation("com.google.guava:guava:29.0-jre")
    implementation("com.google.protobuf:protobuf-java:3.7.0")
    implementation("com.mortennobel:java-image-scaling:0.8.6")
    implementation("commons-codec:commons-codec:1.11")
    implementation("commons-io:commons-io:2.6")
    implementation("commons-logging:commons-logging:1.2")
    implementation("org.apache.commons:commons-compress:1.17")
    implementation("org.apache.commons:commons-lang3:3.7")
    implementation("org.apache.httpcomponents:httpclient:4.5.5")
    implementation("org.json:json:20180130")

    implementation("org.openjfx:javafx-base:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-graphics:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-controls:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-fxml:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-web:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-media:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-swing:$javafxVersion:$javafxPlatform")

    testImplementation("junit:junit:4.13")
}

application {
    mainClass.set("com.xiaomitool.v2.gui.Launcher")
    applicationName = "XiaoMiToolV2"
    // Keep the JavaFX jars on the classpath: the Java launcher refuses to start
    // an Application subclass when JavaFX is not part of the JDK, so the app
    // is started through a plain main class (Launcher) instead.
    applicationDefaultJvmArgs = listOf("-Dfile.encoding=UTF-8")
}

tasks.named<CreateStartScripts>("startScripts") {
    // The default start script name is derived from applicationName; keep the
    // directory name stable for scripts/docs that reference it.
    applicationName = "XiaoMiToolV2"
}

/**
 * Creates a self-contained, runnable directory (lib/ + res/ + launcher script)
 * under build/install/XiaoMiToolV2. Run it with:
 *   ./gradlew installDist
 *   ./build/install/XiaoMiToolV2/bin/XiaoMiToolV2
 */
val installDist by tasks.existing(Sync::class) {
    doLast {
        val installDir = destinationDir
        copy {
            from("res") {
                into("res")
            }
            from("res/tools") {
                include("adb", "fastboot")
                into("res/tools")
            }
            // Languages shipped with the tool (English and Russian) are also
            // copied next to the installation so the UI works offline.
            from("src/main/resources/lang") {
                include("*.xml")
                into("res/lang")
            }
            into(installDir)
        }
        // Make sure the bundled adb/fastboot binaries keep their executable bit.
        listOf("adb", "fastboot").forEach { tool ->
            installDir.resolve("res/tools/$tool").setExecutable(true, false)
        }
    }
}
