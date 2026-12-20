package com.xiaomitool.v2.utility.utils;

import com.xiaomitool.v2.crypto.AES;
import com.xiaomitool.v2.crypto.Hash;
import com.xiaomitool.v2.gui.controller.MainWindowController;
import com.xiaomitool.v2.language.LRes;
import com.xiaomitool.v2.language.Lang;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.resources.ResourcesConst;
import com.xiaomitool.v2.resources.ResourcesManager;
import com.xiaomitool.v2.utility.NotNull;
import com.xiaomitool.v2.xiaomi.XiaomiKeystore;
import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SettingsUtils extends HashMap<String, String> {
    public static final String PREF_DOWNLOAD_DIR = "pref_download_dir";
    public static final String PREF_EXTRACT_DIR = "pref_extract_dir";
    public static final String PREF_SAVE_SESSION = "pref_save_session";
    public static final String SESSION_TOKEN = "session_token";
    public static final String PC_ID = "pcId";
    public static final String REGION = "region";
    public static final String LANGUAGE = "language";
    public static final String lineSeparator = System.lineSeparator();
    public static final String fileSeparator = File.separator;
    /**
     * Directory that holds the user configuration (settings and the saved
     * login session). It lives in the user's home directory rather than in the
     * temporary directory of the installation, so it survives restarts and
     * reinstallations of the application, and stays private to the user.
     */
    private static Path settingsDir() {
        String home = System.getProperty("user.home");
        Path base = (home == null || home.isEmpty()) ? ResourcesManager.getTmpPath() : Paths.get(home, ".xiaomitool");
        try {
            Files.createDirectories(base);
            return base;
        } catch (IOException e) {
            Log.warn("Cannot create settings dir " + base + ": " + e.getMessage());
            return ResourcesManager.getTmpPath();
        }
    }

    private static Path settingsPath() {
        return settingsDir().resolve("settings.app");
    }

    private static Path legacySettingsPath() {
        return ResourcesManager.getTmpPath().resolve("settings.app");
    }

    private static final SettingsUtils instance = new SettingsUtils();
    private static boolean loaded = false, toSave = false;
    private static Region selectedRegion = null;

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path file = settingsPath();
        if (!Files.exists(file) || !Files.isRegularFile(file)) {
            // Migrate settings written by older builds that kept them inside
            // the installation tmp directory.
            Path legacy = legacySettingsPath();
            if (Files.exists(legacy) && Files.isRegularFile(legacy)) {
                file = legacy;
                // Move the legacy file to the per-user location so the next
                // start reads the same settings even if the installation
                // directory is read-only or gets replaced by an update.
                if (!file.equals(settingsPath())) {
                    try {
                        Files.move(file, settingsPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        file = settingsPath();
                        Log.info("Migrated legacy settings to " + file);
                    } catch (IOException e) {
                        Log.warn("Cannot move legacy settings: " + e.getMessage());
                    }
                }
            }
        }
        if (Files.exists(file) && Files.isRegularFile(file)) {
            try {
                loadFileSettings(file);
            } catch (IOException e) {
                Log.error("Failed to load settings file: " + e.getMessage());
            }
        }
    }

    private static void loadFileSettings(@NotNull Path file) throws IOException {
        String content = FileUtils.readAll(file.toFile());
        String[] lines = content.split("\\n");
        Pattern p = Pattern.compile("^([^=]+)=(.*)$");
        for (String line : lines) {
            line = line.trim();
            Matcher m = p.matcher(line);
            if (m.matches()) {
                String val = m.group(2);
                if (!"null".equals(val)) {
                    instance.put(m.group(1), val);
                }
            }
        }
    }

    public static synchronized Path getDownloadPath() {
        String path = getOpt(PREF_DOWNLOAD_DIR);
        if (path != null) {
            return Paths.get(path);
        }
        return ResourcesManager.getTmpPath();
    }

    public static synchronized void saveOpt(String key, String value) {
        toSave = true;
        instance.put(key, value);
    }

    public static synchronized Path getExtractPath() {
        String path = getOpt(PREF_EXTRACT_DIR);
        if (path != null) {
            return Paths.get(path);
        }
        return ResourcesManager.getTmpPath();
    }

    public static SettingsUtils getInstance() {
        return instance;
    }

    public static synchronized String getOpt(String key) {
        return instance.get(key);
    }

    public static File getDownloadFile(String downloadUrl) {
        load();
        String name = FilenameUtils.getName(downloadUrl);
        return getDownloadPath().resolve(name).toFile();
    }

    public static File getExtractFile(File toExtract, int index) {
        load();
        String basename = FilenameUtils.getBaseName(toExtract.getAbsolutePath());
        return getExtractPath().resolve(basename + (index == 0 ? "" : "_" + index)).toFile();
    }

    public static synchronized void unset(String key) {
        toSave = true;
        instance.remove(key);
    }

    /**
     * Settings are read and written from several threads (FX thread, the tool
     * runner and background workers), so access to the map is serialized and
     * the file is replaced atomically (temp file + rename) to never leave a
     * half-written settings file behind.
     */
    public static synchronized void save() {
        if (!toSave) {
            return;
        }
        toSave = false;
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : instance.entrySet()) {
            if (entry.getKey().startsWith("_")) {
                continue;
            }
            builder.append(entry.getKey()).append('=').append(entry.getValue()).append('\n');
        }
        String data = builder.toString().trim();
        try {
            Path file = settingsPath();
            Path tmp = file.resolveSibling("settings.app.tmp");
            FileUtils.writeAll(tmp.toFile(), data);
            try {
                Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.setPosixFilePermissions(file, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
            } catch (Throwable ignored) {
                // Not a POSIX filesystem: keep the default permissions.
            }
        } catch (IOException e) {
            Log.error("Failed to save settings file: " + e.getMessage());
        }
    }

    /**
     * Returns true when the user wants the Xiaomi login session to be kept
     * between runs. Session persistence is enabled by default; the setting in
     * the settings window ("Save user login session") can turn it off.
     */
    public static synchronized boolean isSessionPersistenceEnabled() {
        String saveSession = getOpt(PREF_SAVE_SESSION);
        if (saveSession == null) {
            return true;
        }
        return !"false".equalsIgnoreCase(saveSession);
    }

    public static synchronized void setSessionPersistenceEnabled(boolean enabled) {
        saveOpt(PREF_SAVE_SESSION, enabled ? "true" : "false");
        if (!enabled) {
            clearSession();
        } else {
            saveSession(XiaomiKeystore.getInstance());
        }
        save();
    }

    /**
     * Stores the current Xiaomi credentials on disk (encrypted). Called right
     * after a successful login and on a clean exit.
     */
    public static synchronized void saveSession(XiaomiKeystore keystore) {
        if (keystore == null || keystore.isEmpty()) {
            return;
        }
        if (!isSessionPersistenceEnabled()) {
            return;
        }
        String json = keystore.getJson();
        if (json == null) {
            return;
        }
        saveOptEncrpyted(SESSION_TOKEN, json);
        toSave = true;
        save();
    }

    /**
     * Removes the saved session from memory and from the settings file.
     */
    public static synchronized void clearSession() {
        instance.remove(SESSION_TOKEN);
        instance.remove(SESSION_TOKEN + ".key");
        toSave = true;
        save();
    }

    /**
     * Restores the saved Xiaomi session into the given keystore, if any.
     *
     * @return true when a saved session was restored.
     */
    public static synchronized boolean loadSession(XiaomiKeystore keystore) {
        if (keystore == null || !isSessionPersistenceEnabled()) {
            return false;
        }
        String json = getOptDecrypted(SESSION_TOKEN);
        if (json == null) {
            return false;
        }
        try {
            keystore.restoreCredentials(new org.json.JSONObject(json));
            return keystore.getUserId() != null && keystore.getPassToken() != null;
        } catch (Exception e) {
            Log.warn("Failed to parse saved session: " + e.getMessage());
            return false;
        }
    }

    public static synchronized void saveOptEncrpyted(String key, String value) {
        String txtKey = StrUtils.randomWord(16);
        String md5 = Hash.md5Hex(txtKey);
        String encKey = md5.substring(0, 16);
        String encIV = md5.substring(16, 32);
        String encrypted;
        try {
            encrypted = Base64.getEncoder().encodeToString(AES.aes128cbc_encrypt(encKey.getBytes(StandardCharsets.ISO_8859_1), encIV.getBytes(StandardCharsets.ISO_8859_1), value.getBytes(ResourcesConst.interalCharset())));
        } catch (Exception e) {
            Log.error("Failed to save encrypted data: " + e.getMessage());
            return;
        }
        saveOpt(key, encrypted);
        saveOpt(key + ".key", txtKey);
    }

    public static synchronized String getOptDecrypted(String key) {
        String txtKey = getOpt(key + ".key");
        if (txtKey == null) {
            return null;
        }
        String md5 = Hash.md5Hex(txtKey);
        String encKey = md5.substring(0, 16);
        String encIV = md5.substring(16, 32);
        String decrypted, encrypted = getOpt(key);
        if (encrypted == null) {
            return null;
        }
        try {
            decrypted = new String(AES.aes128cbc_decrypt(encKey.getBytes(StandardCharsets.ISO_8859_1), encIV.getBytes(StandardCharsets.ISO_8859_1), Base64.getDecoder().decode(encrypted)));
        } catch (Exception e) {
            Log.error("Failed to get encrypted data: " + e.getMessage());
            return null;
        }
        return decrypted;
    }

    public static synchronized Region getRegion() {
        if (selectedRegion == null) {
            String code = getOpt(REGION);
            if (code != null) {
                Region region = Region.fromString(code);
                selectedRegion = region;
            }
        }
        return selectedRegion;
    }

    public static synchronized void setRegion(Region region) {
        selectedRegion = region;
        instance.put(REGION, region.toString());
        toSave = true;
        save();
    }

    /**
     * Returns the preferred language code. When the user has not chosen a
     * language yet, the language of the operating system is used if the tool
     * ships a translation for it (for example Russian for a Russian system).
     */
    public static synchronized String getLanguage() {
        String lang = getOpt(LANGUAGE);
        if (lang != null) {
            return lang;
        }
        String sys = java.util.Locale.getDefault().getLanguage();
        if (sys != null) {
            for (String[] bundled : Lang.getBundledLanguages()) {
                if (bundled[0].toLowerCase().startsWith(sys.toLowerCase() + "_")) {
                    return bundled[0];
                }
            }
        }
        return null;
    }

    public static void setLanguage(String langCode) {
        // Do the file read/parse in Lang.load() outside the settings lock:
        // Lang.load() calls SettingsUtils.getLanguage(), so holding this lock
        // while taking Lang's lock would invert the lock order.
        synchronized (SettingsUtils.class) {
            instance.put(LANGUAGE, langCode);
            toSave = true;
            save();
        }
        Lang.load();
        MainWindowController mainWindowController = MainWindowController.getInstance();
        if (mainWindowController != null) {
            mainWindowController.retext();
        }
    }

    public static synchronized String requirePCId() {
        String pcId = getOpt(PC_ID);
        if (StrUtils.isNullOrEmpty(pcId) || "null".equals(pcId)) {
            pcId = XiaomiKeystore.getInstance().getPcId();
            if (StrUtils.isNullOrEmpty(pcId)) {
                XiaomiKeystore.getInstance().setDeviceId(XiaomiKeystore.generateDeviceId());
                pcId = XiaomiKeystore.getInstance().getPcId();
            }
        }
        return pcId;
    }

    public static String requireHashedPCId() {
        return Hash.sha1Hex(requirePCId()).substring(20);
    }

    public static boolean isGlobalRegion() {
        return !Region.CN.equals(getRegion());
    }


    public enum Region {
        EU(LRes.REG_EUROPE, "eu", "reg_europe.png", "_eea_global", "eea"),
        INDIA(LRes.REG_INDIA, "india", "reg_india.png", "_in_global", "in"),
        CN(LRes.REG_CHINA, "cn", "reg_china.png", "", "cn"),
        RUSSIA(LRes.REG_RUSSIA, "russia", "reg_russia.png", "_ru_global", "global"),
        GLOBAL(LRes.REG_GLOBAL, "global", "reg_global.png", "_global", "global"),
        OTHER(LRes.REG_OTHER, "other", "reg_global.png", "", "global");
        private final String toString, drawRes, suffix, fastboot_value;
        private LRes lRes;

        Region(LRes lRes, String toString, String drawRes, String suffix, String fastboot_value) {
            this.lRes = lRes;
            this.toString = toString;
            this.drawRes = drawRes;
            this.suffix = suffix;
            this.fastboot_value = fastboot_value;
        }

        public static Region fromString(String code) {
            for (Region region : Region.values()) {
                if (region.toString().equals(code)) {
                    return region;
                }
            }
            return null;
        }

        public String getFastbootValue() {
            return fastboot_value;
        }

        public String getSuffix() {
            return suffix;
        }

        public String toHuman() {
            return lRes.toString();
        }

        @Override
        public String toString() {
            return toString;
        }

        public String getDrawable() {
            return drawRes;
        }
    }
}
