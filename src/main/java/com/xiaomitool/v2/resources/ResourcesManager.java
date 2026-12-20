package com.xiaomitool.v2.resources;

import com.xiaomitool.v2.engine.ToolManager;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.utility.utils.FileUtils;
import com.xiaomitool.v2.utility.utils.StrUtils;
import javafx.scene.image.Image;
import org.apache.commons.codec.binary.Base64InputStream;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ResourcesManager {
    private static final String TMP_DIR = "tmp";
    private static final String RESOURCE_DIR = "res";
    private static final String TOOLS_DIR = "tools";
    private static final String DRIVER_DIR = "driver";
    private static final String LANG_DIR = "lang";
    private static final String ADB_EXE = "adb";
    private static final String FASTBOOT_EXE = "fastboot";
    private static final String XIAOMITOOL_JAR = "XiaoMiTool.jar";
    private static final String APP_VERSION = "2.2.1";
    /**
     * Languages shipped with the tool (must match Lang.BUNDLED_LANGUAGES).
     */
    private static final java.util.List<String> BUNDLED_LANG_CODES = java.util.Arrays.asList("en_US", "ru_RU", "hi_IN", "kk_KZ");
    private static final String[] BUNDLED_JAR_PREFIXES = {
            "XiaomiToolV2-", "XiaoMiTool", "xiaomitool"
    };
    // Resolved lazily: static initializers run before init() sets the
    // installation root, so eager paths would point at the working directory.
    private static Path[] fastbootFilesWin;
    private static Path[] fastbootFilesMacLin;
    private static final Integer TMP_DIR_SYNC = 1;
    private static Path tmpPath;
    private static Boolean initStatus = null;
    private static Path currentPath;
    private static Path currentJarDirPath;
    private static Path currentJarPath;
    private static Boolean quickUpdateSupported = null;
    private static Path javaLaunchExe = null;
    private static Path ANDROID_INF_PATH = null;

    public static Path[] getFastbootFilesPath() {
        if (ResourcesConst.isWindows()) {
            if (fastbootFilesWin == null) {
                fastbootFilesWin = new Path[]{getToolPath("AdbWinApi.dll", false), getToolPath("AdbWinUsbApi.dll", false), getToolPath("fastboot.exe", true), getToolPath("libwinpthread-1.dll", false)};
            }
            return fastbootFilesWin;
        } else {
            if (fastbootFilesMacLin == null) {
                fastbootFilesMacLin = new Path[]{getToolPath("fastboot")};
            }
            return fastbootFilesMacLin;
        }
    }

    public static void copyResourcesToDir(Path[] resources, Path destinationDir) throws IOException {
        for (Path res : resources) {
            Files.copy(res, destinationDir.resolve(res.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static Path getSystemTmpPath() {
        if (tmpPath == null) {
            String tmp = System.getProperty("java.io.tmpdir");
            if (StrUtils.isNullOrEmpty(tmp)) {
                return fallbackTmpPath();
            }
            Path p = Paths.get(tmp);
            if (!Files.exists(p)) {
                return fallbackTmpPath();
            }
            Path dir = p.resolve("xiaomitool2");
            try {
                Files.createDirectories(dir);
                return dir;
            } catch (IOException e) {
                Log.error("Failed to create tmp directory " + dir + ": " + e.getMessage());
                return fallbackTmpPath();
            }
        }
        return tmpPath;
    }

    public static boolean init() {
        if (initStatus == null) {
            Path p = getXiaomitoolPath();
            boolean res = setCurrentPath(p) || ToolManager.DEBUG_MODE;
            boolean b = findWritableTmpDir();
            Log.info("Temporary dir used: " + getTmpPath());
            initStatus = b && res;
        }
        return initStatus;
    }

    private static Path getXiaomitoolPath() {
        // macOS application bundle: <XiaoMiToolV2.app>/Contents/Resources/app
        // holds the regular distribution layout (lib/ + res/).
        Path bundleApp = Paths.get(".").toAbsolutePath().normalize().resolve("..").resolve("Resources").resolve("app").normalize();
        if (hasResources(bundleApp) && Files.isDirectory(bundleApp.resolve("lib"))) {
            return bundleApp;
        }
        Path cJar = getCurrentJarDirPath();
        if (verifyWorkingDirectoryGood(cJar)) {
            return normalizeRoot(cJar);
        }
        Log.warn("Path not valid working dir:" + cJar);
        cJar = Paths.get(".");
        if (verifyWorkingDirectoryGood(cJar)) {
            return normalizeRoot(cJar);
        }
        Log.warn("Path not valid working dir:" + cJar);
        try {
            Path adbPath = FileUtils.searchFile(getCurrentPath(), ResourcesConst.getOSExe(ADB_EXE), false, 4);
            cJar = adbPath.getParent().getParent().getParent();
            if (verifyWorkingDirectoryGood(cJar)) {
                return cJar;
            }
            Log.warn("Path not valid working dir:" + cJar);
        } catch (Throwable t) {
            Log.warn("Path failed check working dir:" + t.getMessage());
        }
        return null;
    }

    /**
     * A distribution keeps its jars in {@code <root>/lib} and its resources in
     * {@code <root>/res}; all path lookups are relative to the root directory.
     */
    private static Path normalizeRoot(Path path) {
        return isDistributionLayout(path) ? path.getParent() : path;
    }

    private static boolean setCurrentPath(Path path) {
        currentPath = path;
        if (path != null) {
        }
        return path != null;
    }

    private static boolean verifyWorkingDirectoryGood(Path path) {
        if (path == null) {
            return false;
        }
        // Running from compiled classes (gradle run): the application jar does
        // not exist yet, but the resources are taken from the project directory.
        if (isGradleRun() && hasResources(path)) {
            return true;
        }
        if (isDistributionLayout(path)) {
            // Distribution layout (build/install/XiaoMiToolV2 or a packaged app):
            // the launcher lives in <root>/lib, resources in <root>/res.
            return true;
        }
        Path jar = findApplicationJar(path);
        if (jar == null) {
            Log.warn("Path not exists: " + path.resolve(XIAOMITOOL_JAR));
            return false;
        }
        if (!hasResources(path)) {
            Log.warn("Path not exists: " + path.resolve(RESOURCE_DIR).resolve(TOOLS_DIR).resolve(ResourcesConst.getOSExe(ADB_EXE)));
            return false;
        }
        return true;
    }

    private static boolean hasResources(Path path) {
        return path != null
                && Files.exists(path.resolve(RESOURCE_DIR).resolve(TOOLS_DIR).resolve(ResourcesConst.getOSExe(ADB_EXE)));
    }

    private static boolean isGradleRun() {
        return Files.isDirectory(Paths.get("build", "classes", "java", "main"));
    }

    private static boolean isDistributionLayout(Path path) {
        Path root = path.getParent();
        return root != null
                && Files.isRegularFile(root.resolve("lib").resolve("XiaomiToolV2-" + APP_VERSION + ".jar"))
                && hasResources(root);
    }

    /**
     * Finds the application jar in {@code dir}. The jar can have any name/version
     * (e.g. {@code XiaomiToolV2-2.0.0.jar} in the Gradle distribution), so the
     * hard-coded {@code XiaoMiTool.jar} name is only one of the candidates.
     */
    private static Path findApplicationJar(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return null;
        }
        Path legacy = dir.resolve(XIAOMITOOL_JAR);
        if (Files.isRegularFile(legacy)) {
            return legacy;
        }
        for (Path candidateDir : new Path[]{dir, dir.resolve("lib")}) {
            if (!Files.isDirectory(candidateDir)) {
                continue;
            }
            try (Stream<Path> files = Files.list(candidateDir)) {
                Path found = files
                        .filter(Files::isRegularFile)
                        .filter(p -> {
                            String name = p.getFileName().toString().toLowerCase();
                            for (String prefix : BUNDLED_JAR_PREFIXES) {
                                if (name.startsWith(prefix.toLowerCase()) && name.endsWith(".jar")) {
                                    return true;
                                }
                            }
                            return false;
                        })
                        .findFirst()
                        .orElse(null);
                if (found != null) {
                    return found;
                }
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    public static Path getCurrentPath() {
        if (currentPath == null) {
            currentPath = Paths.get(".");
        }
        return currentPath;
    }

    public static Path getResourcesPath() {
        return getCurrentPath().resolve(RESOURCE_DIR);
    }

    /**
     * Returns the root directory of the installation: either the directory
     * containing the application jar, or the distribution root when the
     * launcher is started from {@code <root>/lib}.
     */
    public static Path getInstallDir() {
        return getCurrentPath();
    }

    public static Path getToolsPath() {
        return getResourcesPath().resolve(TOOLS_DIR);
    }

    public static Path getToolPath(String path) {
        return getToolPath(path, true);
    }

    public static Path getToolPath(String path, boolean isExe) {
        if (path == null) {
            return null;
        }
        if (isExe) {
            String extension = ResourcesConst.getOSExeExtension();
            if (!path.toLowerCase().endsWith(extension)) {
                path += extension;
            }
        }
        return getToolsPath().resolve(path);
    }

    public static Path getAdbPath() {
        return getToolPath(ADB_EXE, true);
    }

    public static Path getFastbootPath() {
        return getToolPath(FASTBOOT_EXE, true);
    }

    public static Path getTmpPath() {
        synchronized (TMP_DIR_SYNC) {
            if (tmpPath == null) {
                // Inside a macOS .app bundle the temporary files (logs, lock
                // files, ...) live in the per-user temp dir: writing them
                // into Contents/Resources would break the code signature of
                // the bundle on the first launch.
                if (isMacAppBundle()) {
                    tmpPath = fallbackTmpPath();
                    return tmpPath;
                }
                Path p = getResourcesPath().resolve(TMP_DIR);
                try {
                    Files.createDirectories(p);
                    tmpPath = p;
                } catch (IOException e) {
                    // The installation directory is read-only (e.g. an .app
                    // bundle or a shared install): use a per-user temp dir
                    // instead of writing next to the application.
                    tmpPath = fallbackTmpPath();
                }
            }
            return tmpPath;
        }
    }

    /**
     * True when the current installation root is the {@code Contents/Resources/app}
     * directory of a macOS application bundle.
     */
    public static boolean isMacAppBundle() {
        Path p = getCurrentPath();
        if (p == null) {
            return false;
        }
        p = p.toAbsolutePath().normalize();
        return p.endsWith(Paths.get("Contents", "Resources", "app"));
    }

    /**
     * Returns a writable per-user temporary directory used when the
     * installation directory cannot be written to.
     */
    private static Path fallbackTmpPath() {
        String tmp = System.getProperty("java.io.tmpdir");
        Path base = (tmp == null || tmp.isEmpty()) ? Paths.get(System.getProperty("user.home"), ".xiaomitool") : Paths.get(tmp);
        Path dir = base.resolve("xiaomitool2");
        try {
            Files.createDirectories(dir);
            return dir;
        } catch (IOException e) {
            Log.error("Failed to create fallback tmp directory " + dir + ": " + e.getMessage());
            return getResourcesPath();
        }
    }

    public static Path getLangPath() {
        return getResourcesPath().resolve(LANG_DIR);
    }

    public static Path getLangFilePath(String lang) {
        return getLangPath().resolve(lang + ".xml");
    }

    /**
     * Returns true when the language is shipped with the tool (as a resource
     * in the jar) and does not need to be downloaded from the online server.
     */
    public static boolean isBundledLang(String lang) {
        if (lang == null) {
            return false;
        }
        return ResourcesManager.class.getResource("/lang/" + lang + ".xml") != null
                || hasBundledLangOnDisk(lang);
    }

    /**
     * Returns true when the bundled language file is also available on disk,
     * so it can be loaded directly from the installation directory.
     */
    public static boolean hasBundledLangOnDisk(String lang) {
        if (lang == null) {
            return false;
        }
        if (!BUNDLED_LANG_CODES.contains(lang)) {
            return false;
        }
        return Files.exists(getLangFilePath(lang));
    }

    public static Path getDriverPath() {
        return getResourcesPath().resolve(DRIVER_DIR);
    }

    public static List<Path> getAllInfPaths() throws IOException {
        try (Stream<Path> result = Files.find(getDriverPath(), 3, new BiPredicate<Path, BasicFileAttributes>() {
            @Override
            public boolean test(Path path, BasicFileAttributes basicFileAttributes) {
                if (path == null) {
                    return false;
                }
                String p = path.toString().toLowerCase();
                boolean isRightVersion = !((p.contains("win10") && !ResourcesConst.isWin10()) || (p.contains("win8") && ResourcesConst.isWin10()));
                return basicFileAttributes.isRegularFile() && p.endsWith(".inf") && isRightVersion;
            }
        })) {
            return result.collect(Collectors.toList());
        }
    }

    public static Image b64toImage(byte[] base64encoded) {
        return new Image(new Base64InputStream(new ByteArrayInputStream(base64encoded), false));
    }

    public static Path getLogPath() {
        return getTmpPath().resolve("logs");
    }

    public static Path getCurrentJarDirPath() {
        if (currentJarDirPath == null) {
            try {
                Path jarPath = getCurrentJarPath();
                if (Files.exists(jarPath.getParent())) {
                    currentJarDirPath = jarPath.getParent();
                }
                Log.info("Current jar dir path: " + currentJarDirPath);
            } catch (Exception e) {
                Log.error("Failed to find current jar dir path: " + e.getMessage());
            }
            if (currentJarDirPath == null) {
                Path xiaomiPath = getXiaomitoolPath();
                if (xiaomiPath != null && Files.exists(xiaomiPath.resolve(XIAOMITOOL_JAR))) {
                    currentJarDirPath = xiaomiPath;
                }
            }
        }
        return currentJarDirPath;
    }

    public static Path getCurrentJarPath() {
        if (currentJarPath == null) {
            try {
                Path jarPath = Paths.get(ResourcesManager.class.getProtectionDomain().getCodeSource().getLocation()
                        .toURI());
                if (Files.exists(jarPath)) {
                    currentJarPath = jarPath;
                }
                Log.info("Current jar path: " + currentJarPath);
            } catch (Exception e) {
                Log.error("Failed to find current jar path: " + e.getMessage());
            }
            if (currentJarPath == null) {
                Path xiaomiPath = getXiaomitoolPath();
                if (xiaomiPath != null) {
                    currentJarPath = xiaomiPath.resolve(XIAOMITOOL_JAR);
                    if (!Files.exists(currentJarPath)) {
                        currentJarPath = null;
                    }
                }
            }
        }
        return currentJarPath;
    }

    public static boolean isQuickUpdatedSupported() {
        if (quickUpdateSupported == null) {
            Path p = getCurrentJarDirPath();
            quickUpdateSupported = (p != null && getJavaLaunchExe() != null && checkIfWritable(p));
            Log.info("Quick update supported: " + quickUpdateSupported);
        }
        return quickUpdateSupported;
    }

    public static Path getJavaLaunchExe() {
        return getJavaLaunchExe(ResourcesConst.isWindows() ? "javaw.exe" : "java");
    }

    public static Path getJavaLaunchExe(String javaExe) {
        if (javaLaunchExe == null) {
            try {
                Path currentJarPath = getCurrentJarDirPath();
                if (currentJarPath != null) {
                    Path binPath = currentJarPath.resolve("bin").resolve(javaExe);
                    if (Files.exists(binPath)) {
                        javaLaunchExe = binPath;
                    } else {
                        Log.warn("Java launch path not existing: " + binPath);
                        if (ToolManager.DEBUG_MODE) {
                            binPath = currentJarPath.getParent().getParent().getParent().resolve("bin").resolve(javaExe);
                            if (Files.exists(binPath)) {
                                javaLaunchExe = binPath;
                            } else {
                                Log.warn("Java launch path not existing: " + binPath);
                            }
                        }
                    }
                }
            } catch (Exception e) {
                Log.warn("Cannot resolve Java launch path: " + e.getMessage());
            }
            Log.info("Java launch path: " + javaLaunchExe);
        }
        if (javaLaunchExe == null) {
            try {
                javaLaunchExe = FileUtils.searchFile(getCurrentPath(), javaExe, false, 4);
                if (javaLaunchExe == null) {
                    throw new Exception("not found");
                }
            } catch (Throwable t) {
                Log.warn("Java launch path not in current path: " + t.getMessage());
            }
        }
        if (javaLaunchExe == null) {
            try {
                Path parent = getCurrentPath().normalize().getParent();
                if (parent == null) {
                    throw new Exception("null parent");
                }
                javaLaunchExe = FileUtils.searchFile(parent, javaExe, false, 4);
                if (javaLaunchExe == null) {
                    throw new Exception("not found");
                }
            } catch (Throwable t) {
                Log.warn("Java launch path not in parent path: " + t.getMessage());
            }
        }
        return javaLaunchExe;
    }

    private static synchronized boolean findWritableTmpDir() {
        synchronized (TMP_DIR_SYNC) {
            try {
                Path tmp = getTmpPath();
                if (checkIfWritable(tmp)) {
                    tmpPath = tmp;
                    return true;
                }
                Log.warn("Standard tmp path is not writable, trying java.io.tmpdir");
                tmp = FileUtils.toCanonical(Paths.get(System.getProperty("java.io.tmpdir")).resolve("xiaomitool_v2"));
                if (tmp != null && !Files.exists(tmp)) {
                    tmp.toFile().mkdirs();
                }
                if (checkIfWritable(tmp)) {
                    tmpPath = tmp;
                    return true;
                }
                Log.warn("Failed to get tmp dir: no valid dir found");
                return false;
            } catch (Throwable t) {
                Log.warn("Failed to get tmp dir: " + t.getMessage());
                return false;
            }
        }
    }

    private static boolean checkIfWritable(Path path) {
        if (path == null) {
            return false;
        }
        try {
            Path test = path.resolve(StrUtils.randomWord(16));
            FileUtils.writeAll(test.toFile(), "test");
            Files.delete(test);
            return true;
        } catch (Throwable t) {
            Log.warn("Path not writable: " + t.getMessage());
            Log.printStackTrace(t);
            return false;
        }
    }

    public static Path getAndroidDriverPath() throws IOException {
        if (ANDROID_INF_PATH == null) {
            List<Path> infs = getAllInfPaths();
            for (Path p : infs) {
                if (String.valueOf(p).toLowerCase().contains("android_winusb.inf")) {
                    ANDROID_INF_PATH = p;
                }
            }
        }
        if (ANDROID_INF_PATH == null) {
            throw new IOException("Failed to find the android driver path");
        }
        return ANDROID_INF_PATH;
    }
}
