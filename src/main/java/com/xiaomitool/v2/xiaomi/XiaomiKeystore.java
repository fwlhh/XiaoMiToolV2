package com.xiaomitool.v2.xiaomi;

import com.xiaomitool.v2.inet.CustomHttpException;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.utility.utils.SettingsUtils;
import org.apache.commons.codec.digest.DigestUtils;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.UUID;

public class XiaomiKeystore {
    public static String KEY_MIOTAV3 = "bWl1aW90YXZhbGlkZWQxMQ==";
    private static XiaomiKeystore instance;
    private HashMap<String, XiaomiServiceEntry> serviceMap = new HashMap<>();
    private String userId;
    private String passToken;
    private String deviceId;
    private String pcId;

    /**
     * Logs the user out: clears the in-memory credentials and removes the
     * saved session so it is not restored on the next start.
     */
    public static void clear() {
        instance = new XiaomiKeystore();
        SettingsUtils.clearSession();
    }

    public static String generateDeviceId() {
        return "wb_" + UUID.randomUUID().toString();
    }

    public static XiaomiKeystore getInstance() {
        if (instance == null) {
            instance = new XiaomiKeystore();
        }
        return instance;
    }

    public String getUserId() {
        return userId;
    }

    public String getPassToken() {
        return passToken;
    }

    public String getDeviceId() {
        if (this.deviceId == null) {
            this.deviceId = generateDeviceId();
        }
        return this.deviceId;
    }

    public void setDeviceId(String pcId) {
        this.pcId = pcId;
    }

    public void setCredentials(String userId, String passToken, String deviceId) {
        this.userId = userId;
        this.passToken = passToken;
        this.deviceId = deviceId;
        // Persist the session as soon as the login completes so it survives
        // a restart even if the application is killed without a clean exit.
        SettingsUtils.saveSession(this);
    }

    public void setCredentials(String userId, String passToken) {
        setCredentials(userId, passToken, generateDeviceId());
    }

    public String[] requireServiceKeyAndToken(String sid) throws XiaomiProcedureException, CustomHttpException {
        XiaomiServiceEntry entry = serviceMap.get(sid);
        if (entry == null) {
            entry = new XiaomiServiceEntry(sid, this);
            serviceMap.put(sid, entry);
        }
        return entry.requireSSandST();
    }

    public HashMap<String, String> requireServiceCookies(String sid) throws XiaomiProcedureException, CustomHttpException {
        XiaomiServiceEntry entry = serviceMap.get(sid);
        if (entry == null) {
            entry = new XiaomiServiceEntry(sid, this);
            entry.requireSSandST();
            serviceMap.put(sid, entry);
        }
        return entry.getCookies();
    }

    public boolean isLogged() {
        return this.getUserId() != null && this.getPassToken() != null;
    }

    public String getPcId() {
        if (pcId == null) {
            pcId = DigestUtils.md5Hex(getDeviceId());
        }
        return pcId;
    }

    public String getJson() {
        if (isEmpty()) {
            return null;
        }
        JSONObject object = new JSONObject();
        object.put("passToken", passToken);
        object.put("userId", userId);
        object.put("deviceId", deviceId);
        return object.toString();
    }

    public void setCredentials(JSONObject object) {
        passToken = object.optString("passToken", null);
        userId = object.optString("userId", null);
        deviceId = object.optString("deviceId", null);
    }

    /**
     * Restores the credentials from a previously saved session JSON without
     * writing it back to disk. Used by {@link SettingsUtils} when loading the
     * saved session at startup.
     */
    public void restoreCredentials(JSONObject object) {
        if (object == null) {
            return;
        }
        String savedPassToken = object.optString("passToken", null);
        String savedUserId = object.optString("userId", null);
        String savedDeviceId = object.optString("deviceId", null);
        if (savedPassToken == null || savedPassToken.isEmpty() || savedUserId == null || savedUserId.isEmpty()) {
            Log.warn("Saved session is incomplete, ignoring it");
            return;
        }
        this.passToken = savedPassToken;
        this.userId = savedUserId;
        if (savedDeviceId != null && !savedDeviceId.isEmpty()) {
            this.deviceId = savedDeviceId;
        }
    }

    public boolean isEmpty() {
        return (passToken == null || userId == null || deviceId == null || passToken.isEmpty() || userId.isEmpty());
    }
}
