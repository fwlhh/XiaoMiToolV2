package com.xiaomitool.v2.gui.raw;

import com.xiaomitool.v2.utility.utils.SettingsUtils;
import org.apache.commons.io.IOUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;

public class RawManager {
    public static final String DISCLAIMER = "Disclaimer.txt";

    public static byte[] getRawBytes(String resource) throws IOException {
        InputStream stream = RawManager.class.getResourceAsStream(resource);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        IOUtils.copy(stream, outputStream);
        return outputStream.toByteArray();
    }

    public static String getRawString(String resource) throws IOException {
        return new String(getRawBytes(resource), java.nio.charset.StandardCharsets.UTF_8);
    }

    public static URL getRawURI(String resource) {
        return RawManager.class.getResource(resource);
    }

    public static String getDisclaimer() {
        // Prefer the disclaimer in the language of the interface when one is
        // available (for example Disclaimer.ru.txt for Russian). The active
        // interface language is used first (it can differ from the system
        // locale), then the system locale.
        String lang = null;
        String configured = SettingsUtils.getLanguage();
        if (configured != null && configured.contains("_")) {
            lang = configured.substring(0, configured.indexOf('_'));
        }
        if (lang == null || lang.isEmpty()) {
            lang = java.util.Locale.getDefault().getLanguage();
        }
        String localized = "Disclaimer." + lang + ".txt";
        try {
            if (lang != null && !lang.isEmpty() && RawManager.class.getResource(localized) != null) {
                return new String(getRawBytes(localized), java.nio.charset.StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {
        }
        try {
            return new String(getRawBytes(RawManager.DISCLAIMER), java.nio.charset.StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "Failed to get disclaimer: " + e.getMessage();
        }
    }

    public static InputStream getInputStream(String resource) {
        return RawManager.class.getResourceAsStream(resource);
    }
}
