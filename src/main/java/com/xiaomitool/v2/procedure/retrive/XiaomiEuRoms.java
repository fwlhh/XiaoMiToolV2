package com.xiaomitool.v2.procedure.retrive;

import com.xiaomitool.v2.gui.drawable.DrawableManager;
import com.xiaomitool.v2.inet.CustomHttpException;
import com.xiaomitool.v2.inet.EasyHttp;
import com.xiaomitool.v2.inet.EasyResponse;
import com.xiaomitool.v2.language.LRes;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.rom.RomException;
import com.xiaomitool.v2.rom.ZipRom;
import com.xiaomitool.v2.utility.utils.NumberUtils;
import com.xiaomitool.v2.xiaomi.XiaomiUtilities;
import com.xiaomitool.v2.xiaomi.miuithings.Branch;
import com.xiaomitool.v2.xiaomi.miuithings.Codebase;
import com.xiaomitool.v2.xiaomi.miuithings.MiuiVersion;
import com.xiaomitool.v2.xiaomi.miuithings.RequestParams;
import javafx.scene.image.Image;
import org.json.JSONObject;

import java.util.Locale;

public class XiaomiEuRoms {
    public static final String[] SOURCEFORGE_MIRRORS = new String[]{"master"};
    private static final String EU_METADATA_HOST = "https://raw.githubusercontent.com/zdunex25/ota_metadata/master/updater";
    private static final String STABLE_METADATA_DIR = "getversion-stables";
    private static final String WEEKLY_METADATA_DIR = "getversion";

    public static ZipRom latest(RequestParams params) throws CustomHttpException, RomException {
        String device = params.getDevice();
        final Branch branch = params.getBranch().getDual();
        Log.info("Searching latest ota xiaomi.eu rom for device: " + device + ", branch: " + branch);
        String name = XiaomiUtilities.deviceToXiaomiEuName(device).replace("_", "").toUpperCase(Locale.ROOT);
        String metadataDir = Branch.STABLE.equals(branch) ? STABLE_METADATA_DIR : WEEKLY_METADATA_DIR;
        String url = EU_METADATA_HOST + "/" + metadataDir + "/" + name + ".json";
        EasyResponse response = EasyHttp.get(url);
        if (!response.isAllRight()) {
            throw new RomException("Failed to retrive xiaomi.eu rom data");
        }
        String body = response.getBody();
        Log.info("Xiaomi.eu ota response: " + body);
        JSONObject json;
        try {
            json = new JSONObject(body);
        } catch (Exception e) {
            throw new RomException("Failed to parse xiaomi.eu rom metadata: " + e.getMessage());
        }
        String version = json.optString("version", "");
        String file = json.optString("file", "");
        String android = json.optString("android", "");
        if (version.isEmpty() || file.isEmpty()) {
            throw new RomException("Incomplete xiaomi.eu rom metadata for device: " + device);
        }
        String mirror = SOURCEFORGE_MIRRORS[NumberUtils.getRandom(0, SOURCEFORGE_MIRRORS.length - 1)];
        String downloadUrl = String.format("https://%1$s.dl.sourceforge.net/%2$s", mirror, file);
        MiuiVersion miuiVersion = new MiuiVersion(version);
        Codebase codebase = new Codebase(android);
        return new ZipRom(downloadUrl, miuiVersion, codebase) {
            @Override
            public String getTitle() {
                return branch == null ? LRes.XIAOMIEU_TITLE.toString() : (LRes.XIAOMIEU_TITLE.toString() + " - " + LRes.branchToString(branch));
            }

            @Override
            public String getText() {
                return this.getMiuiVersion() == null ? LRes.XIAOMIEU_AUTO_DOWNLOAD.toString() : (LRes.XIAOMIEU_AUTO_DOWNLOAD.toString() + " - " + this.getMiuiVersion().toString());
            }

            @Override
            public Image getIcon() {
                return DrawableManager.getResourceImage("xiaomieu.png");
            }
        };
    }
}
