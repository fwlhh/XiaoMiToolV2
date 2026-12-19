package com.xiaomitool.v2.xiaomi.romota;

import com.xiaomitool.v2.crypto.Hash;
import com.xiaomitool.v2.inet.CustomHttpException;
import com.xiaomitool.v2.inet.EasyHttp;
import com.xiaomitool.v2.inet.EasyResponse;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.rom.MiuiRom;
import com.xiaomitool.v2.rom.MiuiRom.Kind;
import com.xiaomitool.v2.rom.MiuiTgzRom;
import com.xiaomitool.v2.rom.MiuiZipRom;
import com.xiaomitool.v2.rom.RomException;
import com.xiaomitool.v2.utility.NotNull;
import com.xiaomitool.v2.utility.utils.InetUtils;
import com.xiaomitool.v2.utility.utils.SettingsUtils;
import com.xiaomitool.v2.utility.utils.StrUtils;
import com.xiaomitool.v2.xiaomi.XiaomiCrypto;
import com.xiaomitool.v2.xiaomi.XiaomiKeystore;
import com.xiaomitool.v2.xiaomi.XiaomiProcedureException;
import com.xiaomitool.v2.xiaomi.XiaomiUtilities;
import com.xiaomitool.v2.xiaomi.miuithings.*;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MiuiRomOta {
    private static final String OTA_FILENAME = "filename";
    private static final String OTA_VERSION = "version";
    private static final String OTA_CODEBASE = "codebase";
    private static final String OTA_MD5 = "md5";
    private static final String OTA_TOKEN = "Validate";
    private static final String OTA_BRANCH = "branch";
    private static final String OTA_DESCRIPTION_URL = "descriptionUrl";
    private static final String TRACKER_BASE_URL = "https://raw.githubusercontent.com/XiaomiFirmwareUpdater/miui-updates-tracker/master/data";
    private static final String TRACKER_LATEST_URL = TRACKER_BASE_URL + "/latest.yml";
    private static final String TRACKER_DEVICES_URL = TRACKER_BASE_URL + "/devices.yml";
    private static final String[] REGION_SUFFIXES = {"_eea_global", "_ru_global", "_in_global", "_in_rf_global", "_global"};
    private static Map<String, TrackerEntry> trackerLatestCache = null;

    public static @NotNull
    HashMap<Kind, MiuiZipRom> otaV3_request(RequestParams params) throws XiaomiProcedureException, CustomHttpException {
        return otaV3_request(params, false);
    }

    public static @NotNull
    HashMap<Kind, MiuiZipRom> otaV3_request(RequestParams params, boolean throwOnCode) throws XiaomiProcedureException, CustomHttpException {
        String key = XiaomiKeystore.KEY_MIOTAV3;
        String serviceToken = "";
        int mode = 1;
        String userId = XiaomiKeystore.getInstance().getUserId();
        try {
            String[] tokens = XiaomiKeystore.getInstance().requireServiceKeyAndToken(params.isInternational() ? "miuiota_intl" : "miuiromota");
            mode = 2;
            key = tokens[0];
            serviceToken = tokens[1];
        } catch (XiaomiProcedureException e) {
            if (e.getCode().equals(XiaomiProcedureException.ExceptionCode.NEED_LOGIN)) {
            }
        }
        MiuiRom.Specie specie = params.getSpecie();
        boolean international = !SettingsUtils.Region.CN.equals(SettingsUtils.getRegion());
        if (international && specie != null) {
            international = !specie.isChinese();
        }
        String url = international ? "https://update.intl.miui.com/updates/miotaV3.php" : "https://update.miui.com/updates/miotaV3.php";
        EasyHttp request = new EasyHttp().url(url);
        if (!serviceToken.isEmpty()) {
            request.cookie("serviceToken", InetUtils.urlEncode(serviceToken));
        }
        if (userId != null && !userId.isEmpty()) {
            try {
                params.setId(userId);
                String cuserId = XiaomiCrypto.cloudService_encrypt(userId, XiaomiKeystore.KEY_MIOTAV3);
                request.cookie("uid", InetUtils.urlEncode(cuserId));
                request.cookie("s", "1");
            } catch (Exception e) {
                throw new XiaomiProcedureException(String.format("[otaV3_request] Encryption of user id failed: %s key=%s", e.getMessage(), XiaomiKeystore.KEY_MIOTAV3));
            }
        }
        String postData;
        String json = null;
        try {
            json = params.buildJson();
        } catch (Exception e) {
            throw new XiaomiProcedureException(e.getMessage());
        }
        Log.info("OTAV3 request: " + json);
        try {
            postData = XiaomiCrypto.cloudService_encrypt(json, key);
        } catch (Exception e) {
            throw new XiaomiProcedureException(String.format("[otaV3_request] Encryption failed: %s key=%s", e.getMessage(), key));
        }
        request.field("q", postData);
        request.field("t", serviceToken);
        request.field("s", mode + "");
        EasyResponse response;
        response = request.exec();
        if (!response.isAllRight()) {
            String message = "Ota request response is invalid: ";
            if (response.isCodeRight()) {
                message += "empty response";
            } else {
                message += "http code: " + response.getCode();
            }
            throw new XiaomiProcedureException("[otaV3_request] " + message);
        }
        String decrypted;
        try {
            decrypted = XiaomiCrypto.cloudService_decrypt(response.getBody(), key);
        } catch (Exception e) {
            throw new XiaomiProcedureException("[otaV3_request] Response is invalid: decryption failed: " + e.getMessage());
        }
        Log.info("OTAV3 response: " + decrypted);
        JSONObject jsonData;
        try {
            jsonData = new JSONObject(decrypted);
        } catch (JSONException e) {
            throw new XiaomiProcedureException("[otaV3_request] Json parse failed: " + e.getMessage());
        }
        Kind[] entries = new Kind[]{Kind.LATEST, Kind.CURRENT, Kind.INCREMENTAL, Kind.PACKAGE, Kind.CROSS};
        HashMap<Kind, MiuiZipRom> map = new HashMap<>();
        JSONArray array = jsonData.optJSONArray(Mirrors.DEFAULT_MIRROR_ENTRY);
        Mirrors mirrors = new Mirrors();
        if (array != null) {
            mirrors.setFromJson(array);
        }
        for (Kind entry : entries) {
            JSONObject j = jsonData.optJSONObject(entry.toString());
            if (j == null) {
                continue;
            }
            try {
                MiuiZipRom rom = parseZipRomFromJson(j, entry, params.getSpecie());
                rom.setMirrors(mirrors);
                map.put(entry, rom);
            } catch (XiaomiProcedureException e) {
                Log.warn(e.getMessage());
                continue;
            }
        }
        if (throwOnCode) {
            try {
                JSONObject res = jsonData.getJSONObject("Code");
                int code = res.getInt("code");
                String message = res.getString("message");
                if (code != 2000) {
                    throw new XiaomiProcedureException("Ota response code is " + code + ", description: " + message, XiaomiProcedureException.ExceptionCode.NOT_ALLOWED, message);
                }
            } catch (Throwable t) {
                if (t instanceof XiaomiProcedureException) {
                    throw (XiaomiProcedureException) t;
                }
                Log.error("Should have check ota response code, but parsing failed: " + t.getMessage());
                if (map.isEmpty() || (params.getPkg() != null && !params.getPkg().isEmpty() && !map.containsKey(Kind.PACKAGE))) {
                    throw new XiaomiProcedureException("Failed to get response code: " + t.getMessage(), XiaomiProcedureException.ExceptionCode.NOT_ALLOWED, "Cannot get ota response code");
                }
            }
        }
        return map;
    }

    private static MiuiZipRom parseZipRomFromJson(JSONObject object, Kind kind, MiuiRom.Specie specie) throws XiaomiProcedureException {
        try {
            String filename = object.getString(OTA_FILENAME);
            String s_version = object.getString(OTA_VERSION);
            String s_codebase = object.getString(OTA_CODEBASE);
            String md5 = object.getString(OTA_MD5);
            String token = object.getString(OTA_TOKEN);
            String branch = object.getString(OTA_BRANCH);
            String descriptionUrl = object.optString(OTA_DESCRIPTION_URL, null);
            Branch bbranch = Branch.fromCode(branch);
            return new MiuiZipRom(filename, new MiuiVersion(s_version), bbranch, new Codebase(s_codebase), md5, token, kind, descriptionUrl, specie.toBranch(bbranch));
        } catch (Exception e) {
            return new MiuiZipRom(true);
        }
    }

    private static MiuiTgzRom parseTgzRomFromJson(JSONObject object, Kind kind, MiuiRom.Specie specie) throws XiaomiProcedureException {
        try {
            String filename = object.getString(OTA_FILENAME);
            String s_version = object.getString(OTA_VERSION);
            String s_codebase = object.getString(OTA_CODEBASE);
            String md5 = object.getString(OTA_MD5);
            String descriptionUrl = object.optString(OTA_DESCRIPTION_URL, null);
            return new MiuiTgzRom(filename, new MiuiVersion(s_version), new Codebase(s_codebase), md5, Kind.LATEST, descriptionUrl, specie);
        } catch (Exception e) {
            throw new XiaomiProcedureException("Missing response rom data: " + e.getMessage());
        }
    }

    public static MiuiTgzRom latestFastboot_request(RequestParams params) throws XiaomiProcedureException, CustomHttpException {
        String device = params.getModDevice();
        Branch branch = params.getBranch();
        String region = params.getFastbootRegion();
        String n = params.getCarrier();
        String lang = params.getLanguage();
        String url = String.format("https://update.miui.com/updates/miota-fullrom.php?d=%s&b=%s&r=%s&n=%s&l=%s", device, branch.getCode(), region, n, lang);
        String result = null;
        try {
            result = EasyHttp.get(url).getBody();
            Log.info("OTA Fastboot response: " + result);
            JSONObject json = new JSONObject(result);
            JSONObject jsonrom = json.getJSONObject("LatestFullRom");
            MiuiTgzRom rom = parseTgzRomFromJson(jsonrom, Kind.LATEST, params.getSpecie());
            Mirrors mirrors = new Mirrors();
            try {
                JSONArray array = json.getJSONArray(Mirrors.DEFAULT_MIRROR_ENTRY);
                mirrors.setFromJson(array);
            } catch (Exception e) {
                Log.warn("Failed to parse mirrors in rom response");
            }
            rom.setMirrors(mirrors);
            rom.setBranch(params.getBranch());
            return rom;
        } catch (Exception e) {
            Log.warn("[latestFastboot_request] Official endpoint failed, falling back to tracker: " + e.getMessage());
            return trackerLatestFastboot(params);
        }
    }

    public static MiuiZipRom latestRecovery_request(RequestParams params) throws XiaomiProcedureException, CustomHttpException {
        String salt = "ZmVjZTk0MzY0ZjY=";
        String device = params.getModDevice();
        String codebase = params.getCodebase().toString();
        if (codebase.length() > 3) {
            codebase = codebase.substring(0, 3);
        }
        Branch b = params.getBranch();
        b = b == null ? Branch.STABLE : b.getDual();
        String branch = Branch.STABLE.equals(b) ? "1" : "0";
        String url = "https://update.miui.com/updates/v1/latestverinfo.php";
        EasyResponse response;
        String body = null;
        try {
            response = new MiuiSaltedRequest(salt).url(url).field("sid", "miassistant").field("d", device).field("c", codebase).field("f", branch).exec();
            body = response.getBody();
            Log.info("OTA Recovery response: " + body);
            JSONObject obj = new JSONObject(body);
            int code = obj.optInt("code", 0);
            if (code == 0) {
                throw new XiaomiProcedureException("[latestRecovery_request] Invalid return code from json: zero or not present");
            }
            String downloadLink = obj.optString("data", null);
            if (downloadLink == null) {
                throw new XiaomiProcedureException("[latestRecovery_request] Missing response data in json");
            }
            try {
                return new MiuiZipRom(downloadLink, params.getSpecie());
            } catch (RomException e) {
                throw new XiaomiProcedureException("[latestRecovery_request] Returned download url is malformed or not recognized");
            }
        } catch (XiaomiProcedureException e) {
            throw e;
        } catch (Exception e) {
            Log.warn("[latestRecovery_request] Official endpoint failed, falling back to tracker: " + e.getMessage());
            return trackerLatestRecovery(params);
        }
    }

    public static MiuiTgzRom latestFastboot2_request(RequestParams params) throws XiaomiProcedureException, CustomHttpException {
        String device = params.getModDevice();
        Branch branch = params.getBranch();
        String region = params.getFastbootRegion();
        String n = params.getCarrier();
        String url = String.format("https://update.miui.com/updates/v1/fullromdownload.php?d=%s&b=%s&r=%s&n=%s", device, branch.getCode(), region, n);
        String dl = null;
        try {
            dl = InetUtils.getRedirectUrl(url, "https://en.miui.com/a-234.html");
            Log.info("OTA Fastboot2 response: " + dl);
            if (dl == null) {
                throw new XiaomiProcedureException("[latestFastboot2_request] Null redirect url for " + url);
            }
            if (!XiaomiUtilities.isFastbootFile(dl)) {
                throw new XiaomiProcedureException("[latestFastboot2_request] Redirect url is not a fastboot file");
            }
            return new MiuiTgzRom(dl, params.getSpecie());
        } catch (RomException e) {
            throw new XiaomiProcedureException("[latestFastboot2_request] Returned download url is malformed or not recognized");
        } catch (XiaomiProcedureException e) {
            Log.warn("[latestFastboot2_request] Official endpoint failed, falling back to tracker: " + e.getMessage());
            return trackerLatestFastboot(params);
        }
    }

    public static JSONObject deviceNames_request() throws XiaomiProcedureException, CustomHttpException {
        String salt = "ZjYyYWIxYzNhM2I=";
        String url = "https://update.miui.com/updates/v1/devinfo.php";
        try {
            EasyResponse response = new MiuiSaltedRequest(salt).url(url).field("sid", "miassistant").field("t", "1001").exec();
            JSONObject obj = new JSONObject(response.getBody());
            int code = obj.optInt("code", 0);
            if (code != 0) {
                return obj.getJSONObject("data");
            }
            Log.warn("[deviceNames_request] Official endpoint returned an empty result, falling back to tracker");
        } catch (Exception e) {
            Log.warn("[deviceNames_request] Official endpoint failed, falling back to tracker: " + e.getMessage());
        }
        return trackerDeviceNames();
    }

    private static JSONObject trackerDeviceNames() throws XiaomiProcedureException, CustomHttpException {
        EasyResponse response = EasyHttp.get(TRACKER_DEVICES_URL);
        if (!response.isAllRight()) {
            throw new XiaomiProcedureException("[deviceNames_request] Failed to retrieve device list from tracker");
        }
        JSONObject result = new JSONObject();
        String codename = null;
        for (String line : response.getBody().split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.endsWith(":") && !trimmed.startsWith("-")) {
                codename = trimmed.substring(0, trimmed.length() - 1).trim();
                continue;
            }
            if (codename == null || !trimmed.startsWith("-")) {
                continue;
            }
            String value = trimmed.substring(1).trim();
            if (!result.has(codename)) {
                JSONObject entry = new JSONObject();
                entry.put("display_name_en", value);
                entry.put("display_name", value);
                result.put(codename, entry);
            }
        }
        if (result.length() == 0) {
            throw new XiaomiProcedureException("[deviceNames_request] Empty device list from tracker");
        }
        return result;
    }

    private static MiuiTgzRom trackerLatestFastboot(RequestParams params) throws XiaomiProcedureException {
        try {
            TrackerEntry entry = findTrackerEntry(params, false);
            MiuiTgzRom rom = new MiuiTgzRom(entry.link, params.getSpecie());
            if (entry.md5 != null && !entry.md5.isEmpty() && !"null".equals(entry.md5)) {
                rom.setMd5(entry.md5);
            }
            rom.setBranch(params.getBranch());
            return rom;
        } catch (RomException e) {
            throw new XiaomiProcedureException("[trackerLatestFastboot] Invalid tracker link: " + e.getMessage());
        }
    }

    private static MiuiZipRom trackerLatestRecovery(RequestParams params) throws XiaomiProcedureException {
        try {
            TrackerEntry entry = findTrackerEntry(params, true);
            MiuiZipRom rom = new MiuiZipRom(entry.link, params.getSpecie());
            if (entry.md5 != null && !entry.md5.isEmpty() && !"null".equals(entry.md5)) {
                rom.setMd5(entry.md5);
            }
            rom.setBranch(params.getBranch());
            return rom;
        } catch (RomException e) {
            throw new XiaomiProcedureException("[trackerLatestRecovery] Invalid tracker link: " + e.getMessage());
        }
    }

    private static TrackerEntry findTrackerEntry(RequestParams params, boolean recovery) throws XiaomiProcedureException {
        Map<String, TrackerEntry> entries = trackerLatest();
        String wantedMethod = recovery ? "Recovery" : "Fastboot";
        String wantedBranch = Branch.STABLE.equals(params.getBranch()) ? "Stable" : "Weekly";
        List<String> candidates = new ArrayList<>();
        String modDevice = params.getModDevice();
        candidates.add(modDevice);
        String stripped = XiaomiUtilities.stripCodename(params.getDevice());
        if (stripped != null) {
            String suffix = modDevice != null && modDevice.length() > stripped.length() ? modDevice.substring(stripped.length()) : "";
            if (!suffix.isEmpty()) {
                candidates.add(stripped + suffix);
            }
            candidates.add(stripped);
            for (String extra : REGION_SUFFIXES) {
                candidates.add(stripped + extra);
            }
        }
        for (String candidate : candidates) {
            TrackerEntry entry = entries.get(trackerKey(candidate, wantedBranch, wantedMethod));
            if (entry != null) {
                return entry;
            }
        }
        throw new XiaomiProcedureException("[tracker] No " + wantedMethod + " ROM found for " + modDevice + " (" + wantedBranch + ")");
    }

    private static String trackerKey(String codename, String branch, String method) {
        return codename + "|" + branch + "|" + method;
    }

    private static synchronized Map<String, TrackerEntry> trackerLatest() throws XiaomiProcedureException {
        if (trackerLatestCache != null) {
            return trackerLatestCache;
        }
        EasyResponse response;
        try {
            response = EasyHttp.get(TRACKER_LATEST_URL);
        } catch (CustomHttpException e) {
            throw new XiaomiProcedureException("[tracker] Failed to retrieve latest ROM list: " + e.getMessage());
        }
        if (!response.isAllRight()) {
            throw new XiaomiProcedureException("[tracker] Failed to retrieve latest ROM list");
        }
        Map<String, TrackerEntry> result = new HashMap<>();
        JSONObject current = null;
        for (String line : response.getBody().split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.startsWith("- ")) {
                addTrackerEntry(result, current);
                current = new JSONObject();
                trimmed = trimmed.substring(2).trim();
            }
            if (current == null) {
                continue;
            }
            int sep = trimmed.indexOf(':');
            if (sep <= 0) {
                continue;
            }
            String key = trimmed.substring(0, sep).trim();
            String value = trimmed.substring(sep + 1).trim();
            if (value.length() >= 2 && ((value.startsWith("'") && value.endsWith("'")) || (value.startsWith("\"") && value.endsWith("\"")))) {
                value = value.substring(1, value.length() - 1);
            }
            current.put(key, value);
        }
        addTrackerEntry(result, current);
        if (result.isEmpty()) {
            throw new XiaomiProcedureException("[tracker] Empty latest ROM list");
        }
        trackerLatestCache = result;
        return result;
    }

    private static void addTrackerEntry(Map<String, TrackerEntry> result, JSONObject json) {
        if (json == null) {
            return;
        }
        String codename = json.optString("codename", "");
        String branch = json.optString("branch", "");
        String method = json.optString("method", "");
        String link = json.optString("link", "");
        String version = json.optString("version", "");
        if (codename.isEmpty() || branch.isEmpty() || method.isEmpty() || link.isEmpty() || version.isEmpty()) {
            return;
        }
        String date = json.optString("date", "");
        String key = trackerKey(codename, branch, method);
        TrackerEntry existing = result.get(key);
        if (existing == null || date.compareTo(existing.date) > 0) {
            result.put(key, new TrackerEntry(codename, branch, method, link, version, json.optString("md5", ""), date));
        }
    }

    private static class TrackerEntry {
        final String codename, branch, method, link, version, md5, date;

        TrackerEntry(String codename, String branch, String method, String link, String version, String md5, String date) {
            this.codename = codename;
            this.branch = branch;
            this.method = method;
            this.link = link;
            this.version = version;
            this.md5 = md5;
            this.date = date;
        }
    }
}

class MiuiSaltedRequest extends EasyHttp {
    String salt;

    public MiuiSaltedRequest(String salt) {
        this.salt = salt;
    }

    @Override
    public EasyResponse exec() throws CustomHttpException {
        String random = StrUtils.randomWord(16).toLowerCase();
        String sign = Hash.md5Hex(salt + random);
        super.field("r", random).field("s", sign);
        return super.exec();
    }
}
