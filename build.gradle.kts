import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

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
version = "2.2.1"

/**
 * Deletes a build directory tree without following symbolic links and
 * refuses paths outside the Gradle build directory.
 *
 * Symlinks (such as the `Applications` link staged for the DMG window) are
 * removed as links themselves and never descended into.
 */
fun deleteDirSafely(target: File, allowedRoot: File) {
    val path = target.toPath().toAbsolutePath().normalize()
    val root = allowedRoot.toPath().toAbsolutePath().normalize()
    if (!path.startsWith(root)) {
        throw GradleException("Refusing to delete outside $root: $path")
    }
    if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
    if (Files.isSymbolicLink(path)) {
        Files.deleteIfExists(path)
        return
    }
    Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            if (!file.toAbsolutePath().normalize().startsWith(root)) {
                throw IOException("Refusing to delete symlink target outside $root: $file")
            }
            Files.deleteIfExists(file)
            return FileVisitResult.CONTINUE
        }

        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
            Files.deleteIfExists(dir)
            return FileVisitResult.CONTINUE
        }
    })
}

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
            // Languages shipped with the tool (English, Russian, Hindi,
            // Kazakh) are also copied next to the installation so the UI
            // works offline.
            from("src/main/resources/lang") {
                include("*.xml")
                into("res/lang")
            }
            into(installDir)
        }
        // Make sure the bundled adb/fastboot binaries keep their executable bit.
        if (!org.gradle.internal.os.OperatingSystem.current().isWindows) {
            listOf("adb", "fastboot").forEach { tool ->
                installDir.resolve("res/tools/$tool").setExecutable(true, false)
            }
        }
    }
}

/**
 * Builds a macOS application bundle (XiaoMiToolV2.app) from the installDist
 * output. The bundle is self-contained: it embeds a trimmed Java runtime
 * (created with jlink when a JDK with jlink is available) so users do not
 * need to install Java, and carries the JavaFX native libraries for the
 * target architecture.
 *
 *   ./gradlew macAppDist
 *   ./gradlew macAppZip      (also creates build/distributions/XiaoMiToolV2-<version>-macOS-<arch>.zip)
 */
val macAppName = "XiaoMiToolV2.app"
val macAppDist by tasks.registering {
    dependsOn(installDist)
    val installDir = layout.buildDirectory.dir("install/XiaoMiToolV2")
    val outDir = layout.buildDirectory.dir("macApp")
    val isArm = System.getProperty("os.arch").toLowerCase().let { it == "aarch64" || it == "arm64" }
    val archPriority = if (isArm) "<string>arm64</string><string>x86_64</string>" else "<string>x86_64</string><string>arm64</string>"
    val version = project.version.toString()
    inputs.dir(installDir)
    outputs.dir(outDir)
    doLast {
        val appDir = outDir.get().asFile.resolve(macAppName)
        deleteDirSafely(appDir, layout.buildDirectory.get().asFile)
        val contents = appDir.resolve("Contents")
        val macos = contents.resolve("MacOS")
        val resources = contents.resolve("Resources")
        val app = resources.resolve("app")
        val java = contents.resolve("Java")
        macos.mkdirs(); app.mkdirs()
        // Keep bin/ and lib/ too: the fallback launcher (no jlink) runs bin/XiaoMiToolV2.
        copy { from(installDir.get().asFile) { exclude("res/tmp/**") }; into(app) }
        // Embedded runtime. JavaFX is on the classpath (not the module path),
        // so only the JDK modules used by the tool and JavaFX are needed.
        val jdkHome = System.getProperty("java.home")
        val jlink = File(jdkHome, "bin/jlink")
        val bundledRuntime = jlink.exists() && run {
            val cmd = listOf(
                jlink.absolutePath,
                "--add-modules", "java.base,java.desktop,java.logging,java.management,java.naming,java.net.http,java.prefs,java.scripting,java.security.jgss,java.sql,java.transaction.xa,java.xml,jdk.crypto.ec,jdk.unsupported,jdk.zipfs,jdk.localedata",
                "--strip-debug", "--no-header-files", "--no-man-pages", "--compress=2",
                "--output", java.absolutePath
            )
            val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            val ok = proc.waitFor() == 0
            if (!ok) logger.warn("jlink failed, the app will use the system Java: $out")
            ok
        }
        fun writeExecutable(file: java.io.File, text: String) {
            file.parentFile.mkdirs()
            file.writeText(text)
            file.setExecutable(true, false)
        }
        if (bundledRuntime) {
            // The runtime lives in Contents/Resources/Java (not Contents/MacOS)
            // so codesign treats it as plain bundle resources, not nested code.
            // The JDK launcher looks for the main class on the classpath; the
            // app's start script classpath is mirrored here.
            writeExecutable(macos.resolve("XiaoMiToolV2"), """
                |#!/bin/sh
                |APP="${'$'}(cd "${'$'}(dirname "${'$'}0")/../Resources/app" && pwd)"
                |JAVA="${'$'}(cd "${'$'}(dirname "${'$'}0")/../Resources/Java/bin" && pwd)/java"
                |ICON="${'$'}(cd "${'$'}(dirname "${'$'}0")/../Resources" && pwd)/AppIcon.icns"
                |exec "${'$'}JAVA" -Dfile.encoding=UTF-8 -Dapple.awt.application.name="XiaoMiTool V2" -Xdock:name="XiaoMiTool V2" -Xdock:icon="${'$'}ICON" -cp "${'$'}APP/lib/*" com.xiaomitool.v2.gui.Launcher "${'$'}@"
                |""".trimMargin())
        } else {
            writeExecutable(macos.resolve("XiaoMiToolV2"), """
                |#!/bin/sh
                |APP="${'$'}(cd "${'$'}(dirname "${'$'}0")/../Resources/app" && pwd)"
                |ICON="${'$'}(cd "${'$'}(dirname "${'$'}0")/../Resources" && pwd)/AppIcon.icns"
                |JAVA_OPTS="${'$'}JAVA_OPTS -Dapple.awt.application.name=\"XiaoMiTool V2\" -Xdock:name=\"XiaoMiTool V2\" -Xdock:icon=\"${'$'}ICON\""
                |export JAVA_OPTS
                |exec "${'$'}APP/bin/XiaoMiToolV2" "${'$'}@"
                |""".trimMargin())
        }
        // Finder / Dock icon (the same artwork as the in-app icon.png).
        val appIcon = project.file("src/main/java/com/xiaomitool/v2/gui/drawable/AppIcon.icns")
        if (appIcon.exists()) {
            appIcon.copyTo(resources.resolve("AppIcon.icns"), overwrite = true)
        } else {
            logger.warn("AppIcon.icns not found, the bundle will use the generic icon")
        }
        contents.resolve("Info.plist").writeText("""
            |<?xml version="1.0" encoding="UTF-8"?>
            |<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
            |<plist version="1.0">
            |<dict>
            |    <key>CFBundleName</key><string>XiaoMiTool V2</string>
            |    <key>CFBundleDisplayName</key><string>XiaoMiTool V2</string>
            |    <key>CFBundleIdentifier</key><string>com.xiaomitool.v2</string>
            |    <key>CFBundleVersion</key><string>$version</string>
            |    <key>CFBundleShortVersionString</key><string>$version</string>
            |    <key>CFBundleExecutable</key><string>XiaoMiToolV2</string>
            |    <key>CFBundlePackageType</key><string>APPL</string>
            |    <key>CFBundleInfoDictionaryVersion</key><string>6.0</string>
            |    <key>CFBundleSignature</key><string>????</string>
            |    <key>CFBundleIconFile</key><string>AppIcon</string>
            |    <key>LSMinimumSystemVersion</key><string>11.0</string>
            |    <key>NSHighResolutionCapable</key><true/>
            |    <key>LSArchitecturePriority</key><array>$archPriority</array>
            |</dict>
            |</plist>
            |""".trimMargin())
        // Note: the launcher passes -Xdock:icon (and the app also sets the
        // Dock icon through java.awt.Taskbar at runtime), otherwise macOS
        // shows a generic blue folder for the Java process instead of
        // AppIcon.icns in the Dock, Cmd+Tab and the Dock menu.
        // Optional: ad-hoc code signature so Gatekeeper allows the bundle to
        // be opened locally after downloading (no Developer ID needed).
        // The bundle is sealed after res/tmp is removed: that folder is
        // created at runtime, and a seal that covered it would be broken on
        // the first launch ("a sealed resource is missing or invalid").
        deleteDirSafely(app.resolve("res/tmp"), layout.buildDirectory.get().asFile)
        // The bundled runtime ships its licences read-only; make them
        // writable so the archive tools and "xattr -dr" can replace them
        // without permission errors after the app has been unzipped.
        java.walkTopDown().filter { it.isFile && !it.canWrite() }.forEach { it.setWritable(true, false) }
        // Build a standard layout bundle: the main executable is the
        // Contents/MacOS launcher and everything else lives in Contents/Resources.
        // With the runtime, jars and resources under Contents/MacOS the
        // signature sealed them as "nested code", and unzip tools (which do
        // not keep the BSD xattrs) broke the seal ("a sealed resource is
        // missing or invalid"); as plain resources the seal survives unzip.
        if (bundledRuntime) {
            listOf("Java", "app").forEach { name ->
                val src = contents.resolve(name)
                if (src.isDirectory) {
                    src.renameTo(contents.resolve("Resources").resolve(name))
                }
            }
        }
        val codesign = File("/usr/bin/codesign")
        if (codesign.exists()) {
            val proc = ProcessBuilder(codesign.absolutePath, "--force", "--deep", "--sign", "-", appDir.absolutePath)
                .redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            if (proc.waitFor() != 0) logger.warn("codesign failed: $out")
        }
        logger.lifecycle("macOS app bundle: " + appDir)
    }
}

val macAppDmg by tasks.registering {
    dependsOn(macAppDist)
    val arch = System.getProperty("os.arch").toLowerCase().let { if (it == "aarch64" || it == "arm64") "arm64" else "x64" }
    val macAppDir = layout.buildDirectory.dir("macApp")
    val distDir = layout.buildDirectory.dir("distributions")
    val dmgName = "XiaoMiToolV2-${project.version}-macOS-$arch.dmg"
    inputs.dir(macAppDir)
    inputs.file("tools/mac/dmg-background.png")
    inputs.file("tools/mac/dmg-background@2x.png")
    inputs.file("tools/mac/Instruction.txt")
    outputs.file(distDir.map { it.file(dmgName) })
    doLast {
        val appDir = macAppDir.get().asFile
        val dmg = distDir.get().asFile.resolve(dmgName)
        dmg.parentFile.mkdirs()
        dmg.delete()
        val staging = File(dmg.parentFile, "dmg-staging")
        val rwDmg = File(dmg.parentFile, "dmg-rw.dmg")
        deleteDirSafely(staging, layout.buildDirectory.get().asFile)
        rwDmg.delete()
        staging.mkdirs()
        fun run(vararg cmd: String): String {
            val proc = ProcessBuilder(*cmd).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            if (code != 0) throw GradleException("Command failed (" + code + "): " + cmd.joinToString(" ") + "\n" + out)
            return out
        }
        fun copyApp(src: File, name: String) {
            run("/usr/bin/ditto", src.absolutePath, File(staging, name).absolutePath)
        }
        copyApp(File(appDir, macAppName), macAppName)
        // Drag-to-install target.
        run("/bin/ln", "-s", "/Applications", File(staging, "Applications").absolutePath)
        // Instructions with the copy-paste Terminal commands.
        project.file("tools/mac/Instruction.txt").copyTo(File(staging, "Инструкция.txt"), overwrite = true)
        val bgDir = File(staging, ".background")
        bgDir.mkdirs()
        // A HiDPI TIFF keeps text crisp on Retina displays; Finder renders
        // the 2x representation on scaled screens and the 1x otherwise.
        run("/usr/bin/tiffutil", "-cathidpicheck",
            project.file("tools/mac/dmg-background.png").absolutePath,
            project.file("tools/mac/dmg-background@2x.png").absolutePath,
            "-out", File(bgDir, "background.tif").absolutePath)
        val appIcon = project.file("src/main/java/com/xiaomitool/v2/gui/drawable/AppIcon.icns")
        if (appIcon.exists()) appIcon.copyTo(File(staging, ".VolumeIcon.icns"), overwrite = true)

        // Detach a stale copy of this volume from an interrupted build.
        try {
            run("/usr/bin/hdiutil", "detach", "/Volumes/XiaoMiTool V2", "-force")
        } catch (ignored: Exception) {
        }
        run("/usr/bin/hdiutil", "create", "-fs", "HFS+", "-srcfolder", staging.absolutePath,
            "-volname", "XiaoMiTool V2", "-format", "UDRW", "-ov", rwDmg.absolutePath)
        var mountPoint: File? = null
        try {
            val attachOut = run("/usr/bin/hdiutil", "attach", "-readwrite", "-noverify", "-noautoopen", rwDmg.absolutePath)
            val mountPath = attachOut.lines()
                .map { it.trim().split("\t").last().trim() }
                .firstOrNull { it.startsWith("/Volumes/") }
                ?: throw GradleException("Cannot find DMG mount point in hdiutil output:\n" + attachOut)
            mountPoint = File(mountPath)
            val volumeName = mountPoint.name
            // Custom volume icon in the Finder sidebar / mounted volume.
            if (File("/usr/bin/SetFile").exists() && File(mountPoint, ".VolumeIcon.icns").exists()) {
                run("/usr/bin/SetFile", "-a", "C", mountPoint.absolutePath)
            }
            // Ask Finder to lay out the window: app -> Applications on top,
            // the Terminal instructions are part of the background image.
            val layoutScript = File(dmg.parentFile, "dmg-layout.applescript")
            layoutScript.writeText("""
                |on run argv
                |    set volName to item 1 of argv
                |    tell application "Finder"
                |        tell disk volName
                |            open
                |            set current view of container window to icon view
                |            set toolbar visible of container window to false
                |            set statusbar visible of container window to false
                |            -- 760x446: the background has 26px of spare bottom panel so
                |            -- it fits both with Finder's 26px path bar (420px visible
                |            -- content) and without it; 478 = 446 + 32px title bar.
                |            set the bounds of container window to {200, 200, 960, 678}
                |            set viewOptions to the icon view options of container window
                |            set arrangement of viewOptions to not arranged
                |            set icon size of viewOptions to 96
                |            set background picture of viewOptions to file ".background:background.tif"
                |            set position of item "XiaoMiToolV2.app" of container window to {200, 190}
                |            set position of item "Applications" of container window to {560, 190}
                |            set position of item "Инструкция.txt" of container window to {612, 331}
                |            update without registering applications
                |            delay 2
                |            close
                |        end tell
                |    end tell
                |end run
                |""".trimMargin())
            val layoutOut = run("/usr/bin/osascript", layoutScript.absolutePath, volumeName)
            if (layoutOut.isNotBlank()) logger.lifecycle(layoutOut.trim())
            // Make sure Finder flushed the .DS_Store with the icon positions.
            run("/bin/sync")
        } finally {
            mountPoint?.let {
                try {
                    run("/usr/bin/hdiutil", "detach", it.absolutePath, "-force")
                } catch (e: Exception) {
                    logger.warn("Cannot detach DMG mount point: " + e.message)
                }
            }
        }
        run("/usr/bin/hdiutil", "convert", rwDmg.absolutePath, "-format", "UDZO",
            "-imagekey", "zlib-level=9", "-o", dmg.absolutePath)
        rwDmg.delete()
        deleteDirSafely(staging, layout.buildDirectory.get().asFile)
        logger.lifecycle("macOS disk image: " + dmg)
    }
}

val macAppZip by tasks.registering {
    dependsOn(macAppDist)
    val arch = System.getProperty("os.arch").toLowerCase().let { if (it == "aarch64" || it == "arm64") "arm64" else "x64" }
    val macAppDir = layout.buildDirectory.dir("macApp")
    val distDir = layout.buildDirectory.dir("distributions")
    val zipName = "XiaoMiToolV2-${project.version}-macOS-$arch.zip"
    inputs.dir(macAppDir)
    outputs.file(distDir.map { it.file(zipName) })
    doLast {
        val appDir = macAppDir.get().asFile.resolve(macAppName)
        val zip = distDir.get().asFile.resolve(zipName)
        zip.parentFile.mkdirs()
        zip.delete()
        // Pack with ditto: unlike the Gradle Zip task it keeps the executable
        // bits, symlinks and BSD xattrs of the embedded runtime, so the ad-hoc
        // signature still verifies after the user unzips it.  No
        // --sequesterRsrc: its __MACOSX/._* entries confuse unzip and break the
        // seal again; a plain Finder zip does not need them.
        val staging = File(zip.parentFile, "macApp-zip-staging")
        deleteDirSafely(staging, layout.buildDirectory.get().asFile)
        staging.mkdirs()
        val copyProc = ProcessBuilder("/usr/bin/ditto", appDir.absolutePath, File(staging, macAppName).absolutePath)
            .redirectErrorStream(true).start()
        copyProc.inputStream.bufferedReader().readText()
        if (copyProc.waitFor() != 0) throw GradleException("ditto failed to stage $macAppName")
        val proc = ProcessBuilder("/usr/bin/ditto", "-c", "-k", "--norsrc", staging.absolutePath, zip.absolutePath)
            .redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        val ok = proc.waitFor() == 0
        deleteDirSafely(staging, layout.buildDirectory.get().asFile)
        if (!ok) throw GradleException("ditto failed to create $zipName: $out")
        logger.lifecycle("macOS app archive: " + zip)
    }
}
