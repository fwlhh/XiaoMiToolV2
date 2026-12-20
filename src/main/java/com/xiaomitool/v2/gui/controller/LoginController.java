package com.xiaomitool.v2.gui.controller;

import com.xiaomitool.v2.engine.ToolManager;
import com.xiaomitool.v2.gui.GuiObjects;
import com.xiaomitool.v2.gui.WindowManager;
import com.xiaomitool.v2.gui.theme.Theme;
import com.xiaomitool.v2.gui.visual.CustomButton;
import com.xiaomitool.v2.gui.visual.LoadingAnimation;
import com.xiaomitool.v2.gui.visual.TextScrollPane;
import com.xiaomitool.v2.gui.visual.VisiblePane;
import com.xiaomitool.v2.language.LRes;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.utility.WaitSemaphore;
import com.xiaomitool.v2.utility.utils.CookieUtils;
import com.xiaomitool.v2.xiaomi.XiaomiKeystore;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import java.net.HttpCookie;
import java.net.URI;
import java.util.Locale;

public class LoginController extends DefaultController {
    /**
     * Xiaomi account login page. The account site only understands a few
     * interface locales (zh_CN, en_US, ru_RU, ...); the locale follows the
     * selected interface language, falling back to English for languages it
     * does not ship (for example Hindi or Kazakh).
     */
    private static String loginUrl() {
        return "https://account.xiaomi.com/pass/serviceLogin?sid=passport&json=false&passive=true&hidden=false&_snsDefault=facebook&_locale=" + accountLocale();
    }

    private static String accountLocale() {
        String lang = null;
        String configured = com.xiaomitool.v2.utility.utils.SettingsUtils.getLanguage();
        if (configured != null && configured.contains("_")) {
            lang = configured.substring(0, configured.indexOf('_')).toLowerCase();
        }
        if (lang == null || lang.isEmpty()) {
            lang = Locale.getDefault().getLanguage().toLowerCase();
        }
        // Locales known to be served by the Xiaomi account site.
        if (java.util.Arrays.asList("ru", "zh", "en", "de", "es", "fr", "it", "pt", "id", "tr", "th", "vi", "ja", "ko", "ar").contains(lang)) {
            return lang;
        }
        return "en";
    }
    /**
     * The JavaFX WebView announces itself as "Macintosh; PPC Mac OS X ...
     * JavaFX/17 Safari/616.1", which makes the Xiaomi account page serve an
     * old/incompatible flow. Report a regular desktop browser instead.
     */
    private static final String WEBVIEW_USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15";

    private static final int MAX_LOAD_ATTEMPTS = 4;
    private static final long RETRY_DELAY_MILLIS = 1200;
    private static volatile boolean loggedIn = false;
    private static Thread loginThread = null;
    @FXML
    private HBox HEADER;
    @FXML
    private ImageView IMG_CLOSE;
    @FXML
    private WebView BROWSER;
    @FXML
    private Hyperlink WHY_LOGIN;
    @FXML
    private StackPane CONTENT;
    private WebEngine ENGINE;
    private VisiblePane BROWSER_AREA;
    private Node LOADING_NODE = new LoadingAnimation.WithText(LRes.LOADING, 70), CURRENT_NODE;
    private String passToken = null, userId = null, deviceId = null;
    private boolean isWhyLogin = false;
    private TextScrollPane WHY_LOGIN_TEXT = null;
    private boolean loadingLocalContent = false;
    private volatile boolean loginDone = false;
    private Thread cookieWatcher = null;
    private CookieUtils.EventCookieAdd cookieListener = null;
    private int loadAttempts = 0;

    public static boolean isLogged() {
        return loggedIn;
    }

    public static void loginClick() {
        if (loggedIn) {
            logout();
        } else {
            if (loginThread != null && loginThread.isAlive()) {
                return;
            }
            Runnable runnable = loginRunnable();
            loginThread = new Thread(new Runnable() {
                @Override
                public void run() {
                    runnable.run();
                    Platform.runLater(new Runnable() {
                        @Override
                        public void run() {
                            if (isLogged()) {
                                WindowManager.toast(LRes.LOGIN_SUCCESS.toString());
                            } else {
                                WindowManager.toast(LRes.LOGIN_CANCELED.toString());
                            }
                        }
                    });
                }
            });
            loginThread.start();
        }
    }

    public static void logout() {
        CookieUtils.clear();
        XiaomiKeystore.clear();
        setLoginNumber(null);
    }

    public static Runnable loginRunnable() {
        return new Runnable() {
            @Override
            public void run() {
                String userId = XiaomiKeystore.getInstance().getUserId();
                if (userId != null && !userId.isEmpty()) {
                    Platform.runLater(new Runnable() {
                        @Override
                        public void run() {
                            setLoginNumber(userId);
                        }
                    });
                    return;
                }
                WaitSemaphore semaphore = new WaitSemaphore(0);
                Platform.runLater(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Stage stage = WindowManager.launchLogin();
                            stage.setOnHidden(new EventHandler<WindowEvent>() {
                                @Override
                                public void handle(WindowEvent event) {
                                    semaphore.increase();
                                }
                            });
                        } catch (Exception e) {
                            semaphore.increase();
                        }
                    }
                });
                try {
                    semaphore.waitOnce();
                } catch (InterruptedException e) {
                    Log.error("Login thread interrupted: " + e.getMessage());
                }
            }
        };
    }

    public static void setLoginNumber(String userId) {
        if (userId == null) {
            userId = "";
        }
        final String uid = userId;

        GuiObjects.runOnReady(GuiObjects.LOGIN_NUMBER, node -> {
            Label uidLabel = (Label) node;
            if (uidLabel == null) {
                Log.error("Cannot set userId label: null object");
            } else {
                uidLabel.setText(uid);
            }
            return true;
        });

        loggedIn = !userId.isEmpty();
        final String text = loggedIn ? LRes.LOGOUT.toString() : LRes.LOGIN.toString();
        GuiObjects.runOnReady(GuiObjects.LOGIN_LINK, node -> {
            Hyperlink link = (Hyperlink) node;
            if (link == null) {
                Log.error("Cannot set login hyperLink: null object");
            } else {
                link.setText(text);
            }
            return true;
        });

    }

    @Override
    protected void initialize() {
        setCloseImage(IMG_CLOSE);
        initHeaderDrag(HEADER);
        // Release the cookie listener and the polling thread as soon as the
        // window is closed, even when the user cancelled the login.
        primaryStage.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> stopLoginResources());
        initBrowser();
        initOnClick();
        initText();
    }

    private void stopLoginResources() {
        loginDone = true;
        Thread watcher = cookieWatcher;
        cookieWatcher = null;
        if (watcher != null) {
            watcher.interrupt();
        }
        CookieUtils.EventCookieAdd listener = cookieListener;
        cookieListener = null;
        if (listener != null) {
            CookieUtils.removeCookieListener(listener);
        }
    }

    private void initText() {
        WHY_LOGIN.setText(LRes.LOGIN_WHY_LOGIN.toString());
        WHY_LOGIN.setTextFill(Theme.ACCENT_HOVER);
    }

    private void initOnClick() {
        WHY_LOGIN.setOnMouseClicked(event -> {
            if (isWhyLogin) {
                BROWSER_AREA.add(CURRENT_NODE);
                WHY_LOGIN.setText(LRes.LOGIN_WHY_LOGIN.toString());
            } else {
                if (WHY_LOGIN_TEXT == null) {
                    Text loginText = new Text(LRes.LOGIN_WHY_LOGIN_TEXT.toString());
                    loginText.setFont(Font.font(14));
                    loginText.setTextAlignment(TextAlignment.CENTER);
                    WHY_LOGIN_TEXT = new TextScrollPane(loginText);
                    WHY_LOGIN_TEXT.setPadding(new Insets(30, 60, 30, 60));
                }
                BROWSER_AREA.add(WHY_LOGIN_TEXT);
                WHY_LOGIN.setText(LRes.OK_UNDERSTAND.toString());
            }
            isWhyLogin = !isWhyLogin;
        });
    }

    private void initBrowser() {
        BROWSER_AREA = new VisiblePane(CONTENT);
        BROWSER_AREA.add(LOADING_NODE);
        // A fresh WebView engine for every login window: engine cookies live
        // in memory for the lifetime of the engine, so a new one starts
        // signed out and the account page is shown in its login state.
        ENGINE = BROWSER.getEngine();
        ENGINE.setJavaScriptEnabled(true);
        ENGINE.setUserAgent(WEBVIEW_USER_AGENT);
        // A saved session means the user is already logged in: there is no
        // need to ask for the credentials again. Close the login window and
        // keep the restored session.
        XiaomiKeystore keystore = XiaomiKeystore.getInstance();
        if (keystore.isLogged() && !keystore.isEmpty()) {
            Log.info("Session already restored for user " + keystore.getUserId() + ", closing login window");
            Platform.runLater(() -> {
                setLoginNumber(keystore.getUserId());
                WindowManager.toast(LRes.LOGIN_SUCCESS.toString());
                ToolManager.closeStage(primaryStage);
            });
            return;
        }
        cookieListener = new CookieUtils.EventCookieAdd() {
            @Override
            public boolean run(URI url, HttpCookie cookie) {
                String name = cookie.getName();
                if ("passToken".equals(name)) {
                    passToken = cookie.getValue();
                } else if ("deviceId".equals(name)) {
                    deviceId = cookie.getValue();
                } else if ("userId".equals(name)) {
                    userId = cookie.getValue();
                }
                if (passToken != null && userId != null && deviceId != null && !passToken.isEmpty() && !userId.isEmpty() && !deviceId.isEmpty()) {
                    loginDone();
                    return false;
                }
                return true;
            }
        };
        CookieUtils.addCookieListener(cookieListener);
        ENGINE.getLoadWorker().stateProperty().addListener((observable, oldValue, newValue) -> {
            if (loadingLocalContent) {
                return;
            }
            if (BROWSER_AREA == null) {
                return;
            }
            if (Worker.State.RUNNING.equals(newValue)) {
                setLoadingPage();
            } else if (Worker.State.FAILED.equals(newValue)) {
                onLoadFailed();
            } else if (Worker.State.SUCCEEDED.equals(newValue)) {
                // The login form on account.xiaomi.com is a React page with its
                // own client-side router: after the first document loads, the
                // engine moves to the password form without a new SUCCEEDED
                // event. Keep the WebView visible once the account page is
                // loaded (otherwise it stays hidden behind the loading
                // spinner and the user cannot log in).
                loadAttempts = 0;
                setBrowserPage();
                // The page keeps navigating inside the engine (document load
                // -> password form -> captcha -> callback), so the cookies are
                // polled while the login window is open.
                startCookieWatcher();
            }
        });
        loadLoginPage();
    }

    /**
     * Reads the sign-in cookies of the Xiaomi account from the WebView
     * itself. The JavaFX WebView keeps its cookies in its own store and does
     * not expose them through java.net.CookieHandler, so the login completes
     * as soon as the cookies are present after the page reports success
     * (the page navigates back to the service callback).
     */
    private void readSignInCookies() {
        if (ENGINE == null || loginDone) {
            return;
        }
        try {
            Object result = ENGINE.executeScript(
                    "(function(){var m={};document.cookie.split(/;\\s*/).forEach(function(p){var i=p.indexOf('=');if(i>0)m[p.substring(0,i)]=decodeURIComponent(p.substring(i+1));});" +
                            "return JSON.stringify({c:m,href:location.href,title:document.title});})()");
            if (result == null) {
                return;
            }
            org.json.JSONObject data = new org.json.JSONObject(String.valueOf(result));
            org.json.JSONObject cookies = data.optJSONObject("c");
            if (cookies == null) {
                return;
            }
            String pt = optCookie(cookies, "passToken");
            String uid = optCookie(cookies, "userId");
            String did = optCookie(cookies, "deviceId");
            if (pt != null && uid != null && did != null) {
                Log.info("Sign-in cookies found in the WebView");
                loginDone(uid, pt, did);
            }
        } catch (Throwable t) {
            Log.warn("Cannot read sign-in cookies: " + t.getMessage());
        }
    }

    private void startCookieWatcher() {
        if (cookieWatcher != null && cookieWatcher.isAlive()) {
            return;
        }
        cookieWatcher = new Thread(() -> {
            while (!loginDone) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    return;
                }
                Platform.runLater(this::readSignInCookies);
            }
        }, "LoginCookieWatcher");
        cookieWatcher.setDaemon(true);
        cookieWatcher.start();
    }

    private static String optCookie(org.json.JSONObject cookies, String name) {
        String value = cookies.optString(name, null);
        if (value == null || value.isEmpty() || "null".equals(value) || "undefined".equals(value)) {
            return null;
        }
        return value;
    }

    private void loadLoginPage() {
        if (loginDone) {
            return;
        }
        loadAttempts++;
        Log.info("Loading login page, attempt " + loadAttempts + " of " + MAX_LOAD_ATTEMPTS);
        ENGINE.load(loginUrl());
    }

    /**
     * The Xiaomi account host sometimes drops the TLS handshake of the
     * JavaFX WebView engine (java.lang.Throwable: SSL handshake failed), while
     * a fresh request usually succeeds. Retry a few times before showing the
     * connection error, and offer a manual retry as well.
     */
    private void onLoadFailed() {
        if (loginDone) {
            return;
        }
        Throwable error = ENGINE.getLoadWorker().getException();
        Log.warn("Login page load failed (attempt " + loadAttempts + " of " + MAX_LOAD_ATTEMPTS + "): " + error);
        if (loadAttempts < MAX_LOAD_ATTEMPTS) {
            setLoadingPage();
            Thread retryThread = new Thread(() -> {
                try {
                    Thread.sleep(RETRY_DELAY_MILLIS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                Platform.runLater(() -> {
                    if (!loginDone) {
                        loadLoginPage();
                    }
                });
            }, "LoginRetry");
            retryThread.setDaemon(true);
            retryThread.start();
            return;
        }
        setErrorPage();
    }

    private void retryLogin() {
        loadAttempts = 0;
        setLoadingPage();
        loadLoginPage();
    }

    private void loginDone() {
        loginDone(userId, passToken, deviceId);
    }

    private void loginDone(String uid, String token, String did) {
        if (loginDone) {
            return;
        }
        loginDone = true;
        userId = uid;
        passToken = token;
        deviceId = did;
        Log.info("Logged in successfully: " + uid);
        // Registration is done: stop polling and drop the cookie listener.
        Thread watcher = cookieWatcher;
        cookieWatcher = null;
        if (watcher != null) {
            watcher.interrupt();
        }
        CookieUtils.EventCookieAdd listener = cookieListener;
        cookieListener = null;
        if (listener != null) {
            CookieUtils.removeCookieListener(listener);
        }
        // setCredentials() persists the session (when enabled in settings),
        // so the login survives an application restart.
        XiaomiKeystore.getInstance().setCredentials(uid, token, did);
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                setLoginNumber(uid);
                ToolManager.closeStage(primaryStage);
            }
        });
    }

    private void setLoadingPage() {
        CURRENT_NODE = LOADING_NODE;
        if (!isWhyLogin) {
            BROWSER_AREA.add(CURRENT_NODE);
        }
    }

    private void setErrorPage() {
        loadingLocalContent = true;
        Text title = new Text(LRes.LOGIN_LOAD_ERROR_TITLE.toString());
        title.setFill(Theme.TEXT);
        title.setFont(Font.font(18));
        Text description = new Text(LRes.LOGIN_LOAD_ERROR_TEXT.toString());
        description.setFill(Theme.TEXT_SECONDARY);
        description.setFont(Font.font(13));
        description.setWrappingWidth(380);
        description.setTextAlignment(TextAlignment.CENTER);
        CustomButton retry = new CustomButton(LRes.LOGIN_TRY_AGAIN);
        retry.setOnAction(event -> retryLogin());
        VBox box = new VBox(14, title, description, retry);
        box.setAlignment(javafx.geometry.Pos.CENTER);
        box.setPadding(new Insets(40));
        setBrowserContent(box);
        loadingLocalContent = false;
    }

    private void setBrowserContent(Node node) {
        CURRENT_NODE = node;
        if (!isWhyLogin) {
            BROWSER_AREA.add(CURRENT_NODE);
        }
    }

    private void setBrowserPage() {
        CURRENT_NODE = BROWSER;
        if (!isWhyLogin) {
            BROWSER_AREA.add(CURRENT_NODE);
        }
    }
}
