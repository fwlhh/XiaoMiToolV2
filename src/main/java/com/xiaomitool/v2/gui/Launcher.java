package com.xiaomitool.v2.gui;

/**
 * Entry point for the application.
 *
 * <p>The JVM refuses to start a class that directly extends {@link javafx.application.Application}
 * when JavaFX is loaded from the classpath instead of the module path ("JavaFX runtime components
 * are missing"). Starting the app through a plain main class avoids that check and keeps the
 * classpath layout used by the Gradle distribution simple and portable across JDKs and
 * platforms.
 */
public final class Launcher {
    private Launcher() {
    }

    public static void main(String[] args) {
        MainWindow.main(args);
    }
}
