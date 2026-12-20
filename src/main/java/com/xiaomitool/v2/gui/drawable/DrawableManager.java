package com.xiaomitool.v2.gui.drawable;

import javafx.scene.image.Image;

import java.net.URL;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DrawableManager {
    /** Decoded images are immutable and reused by all views; avoid re-reading the classpath. */
    private static final Map<String, Image> IMAGE_CACHE = new ConcurrentHashMap<>();

    public static final String LOCAL_PC = "localpc.png";
    public static final String FASTBOOT_LOGO = "fastboot.png";
    public static final String MIUI10 = "miui10.png";
    public static final String NO_CONNECTION = "no_connection.png";
    public static final String DEVICE_AUTH = "device_auth.png";
    public static final String ERROR = "error.png";

    public static URL getResource(String name) {
        return DrawableManager.class.getResource(name);
    }

    public static URL getPng(String name) {
        if (!name.endsWith(".png")) {
            name += ".png";
        }
        return getResource(name);
    }

    public static Image getResourceImage(String name) {
        URL url = getResource(name);
        if (url == null) {
            return null;
        }
        return IMAGE_CACHE.computeIfAbsent(name, key -> new Image(url.toString()));
    }
}
