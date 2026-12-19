package com.xiaomitool.v2.engine;

import com.xiaomitool.v2.engine.actions.ActionsStatic;
import com.xiaomitool.v2.gui.GuiUtils;
import com.xiaomitool.v2.gui.SplashScreen;
import com.xiaomitool.v2.gui.WindowManager;
import com.xiaomitool.v2.gui.controller.LoginController;
import com.xiaomitool.v2.gui.drawable.DrawableManager;
import com.xiaomitool.v2.language.Lang;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.resources.ResourcesConst;
import com.xiaomitool.v2.resources.ResourcesManager;
import com.xiaomitool.v2.utility.RunnableMessage;
import com.xiaomitool.v2.utility.utils.MutexUtils;
import com.xiaomitool.v2.utility.utils.SettingsUtils;
import com.xiaomitool.v2.utility.utils.StrUtils;
import com.xiaomitool.v2.utility.utils.UpdateUtils;
import com.xiaomitool.v2.xiaomi.XiaomiKeystore;
import javafx.application.Platform;
import javafx.stage.Stage;

import java.util.ArrayList;
import java.util.List;

public class ToolManager {
    public static final String TOOL_VERSION = "2.1.0";
    public static final String URL_DONATION = "https://www.xiaomitool.com/V2/donate";
    public static final String TOOL_VERSION_EX = "macOS";
    public static final String XMT_HOST = "https://www.xiaomitool.com/V2";
    public static final String URL_UPDATE_V2 = XMT_HOST + "/updateV2.php";
    public static final String URL_LATEST = XMT_HOST + "/latest";
    /**
     * The upstream update service (updateV2.php / latest) only knows the
     * original XiaoMiTool builds: it reports version 9.11.10 as the latest and
     * offers the old, unmaintained XiaoMiTool.jar as an update. This fork has
     * its own releases, so updates are checked on the fork's GitHub releases
     * instead and the upstream service is never used for updates.
     */
    public static final String FORK_GITHUB_REPO = "fwlhh/XiaoMiToolV2";
    public static final String URL_FORK_RELEASES = "https://api.github.com/repos/" + FORK_GITHUB_REPO + "/releases/latest";
    public static final String URL_FORK_RELEASE_PAGE = "https://github.com/" + FORK_GITHUB_REPO + "/releases/latest";
    public static final boolean DEBUG_MODE = false;
    private static final List<Stage> activeStages = new ArrayList<>();
    private static boolean exiting = false;
    private static String runningInstanceId = null;
    private static RunnableMessage ON_BEFORE_CLOSE = null;
    private static final RunnableMessage ASK_FEEDBACK = new RunnableMessage() {
        @Override
        public int run() throws InterruptedException {
            ToolManager.setOnExitAskForFeedback(false);
            return 0;
        }
    };

    public static String getFeedbackUrl() {
        return XMT_HOST + "/feedback";
    }

    public static void init(Stage primaryStage, String[] args) throws Exception {
        if (UpdateUtils.checkUpdateKillMe(args)) {
            System.exit(0);
            return;
        }
        final SplashScreen splashScreen = new SplashScreen(WindowManager.DEFAULT_TITLE, DrawableManager.getResourceImage("splash.png"));
        WindowManager.runNowOrLater(() -> splashScreen.start(new Stage()));

        if (!ResourcesManager.init()) {
            Log.error("Failed to init resources dir");
        }
        Log.init();
        boolean isSingleInstance = MutexUtils.lock();
        if (!isSingleInstance) {
            ToolManager.exit(1);
            return;
        }
        SettingsUtils.load();
        ActionsStatic.LOAD_ONLINE_LANGS(XMT_HOST).run();
        GuiUtils.init();
        checkLoadSession();
        Lang.load();
        //WindowManager.runNowOrLater(splashScreen::stopSplash);
        Log.info("Starting XiaoMiTool V2 " + TOOL_VERSION + " : " + ResourcesConst.getLogString());
        WindowManager.runNowOrLater(() -> WindowManager.launchMain(primaryStage, new RunnableMessage() {
            @Override
            public int run() throws InterruptedException {
                ActionsStatic.CLOSING().run();
                RunnableMessage r = ON_BEFORE_CLOSE;
                if (r != null) {
                    return r.run();
                }
                return 0;
            }
        }));

    }

    public static void showStage(Stage stage) {
        if (stage == null) {
            return;
        }
        activeStages.add(stage);
        SplashScreen splashScreen = SplashScreen.getInstance();
        if (splashScreen != null) {
            splashScreen.stopSplash();
        }
        stage.show();
        stage.requestFocus();
    }

    public static void closeStage(Stage stage) {
        if (stage == null) {
            return;
        }
        activeStages.remove(stage);
        stage.close();
    }

    public synchronized static void exit(int code) {
        if (exiting) {
            return;
        }
        exiting = true;
        saveOptions();
        Platform.runLater(() -> {
            for (Stage stage : activeStages) {
                Platform.runLater(new Runnable() {
                    @Override
                    public void run() {
                        stage.close();
                    }
                });
            }
            Log.closeLogFile();
            MutexUtils.unlock();
            Platform.runLater(new Runnable() {
                @Override
                public void run() {
                    ToolManager.closeStage(WindowManager.mainWindow());
                }
            });
            System.exit(code);
        });
    }

    private static void saveOptions() {
        checkSaveSession();
        SettingsUtils.save();
    }

    private static void checkSaveSession() {
        String pcId = XiaomiKeystore.getInstance().getPcId();
        if (pcId != null) {
            SettingsUtils.saveOpt(SettingsUtils.PC_ID, pcId);
        }
        if (!SettingsUtils.isSessionPersistenceEnabled()) {
            return;
        }
        if (XiaomiKeystore.getInstance().isEmpty()) {
            return;
        }
        SettingsUtils.saveSession(XiaomiKeystore.getInstance());
    }

    public static void checkLoadSession() {
        String pcId = SettingsUtils.requirePCId();
        if (pcId != null) {
            XiaomiKeystore.getInstance().setDeviceId(pcId);
        }
        if (!SettingsUtils.isSessionPersistenceEnabled()) {
            return;
        }
        final XiaomiKeystore keystore = XiaomiKeystore.getInstance();
        if (!SettingsUtils.loadSession(keystore)) {
            Log.info("No saved Xiaomi session found");
            return;
        }
        Log.info("Restored saved Xiaomi session for user " + keystore.getUserId());
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                LoginController.setLoginNumber(keystore.getUserId());
            }
        });
    }

    public static String getRunningInstanceId() {
        if (runningInstanceId == null) {
            runningInstanceId = StrUtils.randomWord(16);
        }
        return runningInstanceId;
    }

    public static void setOnExitAskForFeedback(boolean ask) {
        ON_BEFORE_CLOSE = ask ? ASK_FEEDBACK : null;
    }


}
