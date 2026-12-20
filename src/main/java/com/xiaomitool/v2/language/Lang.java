package com.xiaomitool.v2.language;

import com.xiaomitool.v2.inet.CustomHttpException;
import com.xiaomitool.v2.inet.EasyHttp;
import com.xiaomitool.v2.inet.EasyResponse;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.resources.ResourcesManager;
import com.xiaomitool.v2.utility.Pair;
import com.xiaomitool.v2.utility.utils.SettingsUtils;
import com.xiaomitool.v2.utility.utils.XmlUtils;
import org.apache.commons.codec.digest.DigestUtils;
import org.json.JSONArray;
import org.json.JSONObject;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class Lang {
    private static final String STRING_ELEMNENT_NAME = "string";
    private static final String STRING_ID = "id";
    /**
     * Languages that ship with the tool, so the UI works without internet
     * access and without relying on the (now unreliable) online lang server.
     * The name is what is shown in the language combo box.
     */
    private static final String[][] BUNDLED_LANGUAGES = {
            {"en_US", "English"},
            {"ru_RU", "Русский"},
            {"hi_IN", "हिन्दी"},
            {"kk_KZ", "Қазақша"},
    };
    private static final HashMap<String, LinkedHashMap<String, RegionLanguage>> loadedLanguages = new HashMap<>();
    /**
     * Replaced as a whole after parsing (never mutated in place) so readers
     * on the JavaFX thread always see a complete dictionary; volatile gives
     * safe publication across threads.
     */
    private static volatile HashMap<String, String> dictionary = new HashMap<>();
    private static volatile HashMap<String, String> englishDictionary = new HashMap<>();
    private static String langHost = null;

    public static void initOnlineLangs(String host) throws CustomHttpException {
        langHost = host + "/lang";
        // The online language index only lists a few languages (en, it, es, hu)
        // and the translations on that server belong to the original tool, not
        // to this fork: do not download them. Only the bundled languages are
        // offered, so the UI is consistent and works offline.
        registerBundledLanguages();
    }

    private static synchronized void registerLanguage(RegionLanguage rl) {
        LinkedHashMap<String, RegionLanguage> subMap = loadedLanguages.computeIfAbsent(rl.getLangCode(), k -> new LinkedHashMap<>());
        subMap.put(rl.getRegionCode(), rl);
    }

    /**
     * Makes sure the languages shipped inside the tool are always offered in
     * the settings window, even when the online language index is unreachable.
     */
    private static synchronized void registerBundledLanguages() {
        for (String[] bundled : BUNDLED_LANGUAGES) {
            String[] parts = bundled[0].split("_", 2);
            String lang = parts[0];
            String reg = parts.length > 1 ? parts[1] : "";
            RegionLanguage existing = getBestFittingRegionLanguage(lang, reg);
            if (existing != null) {
                // Prefer the name bundled with the tool for the language
                // shipped inside it (for example "Русский" instead of "русский").
                existing.lang_name = bundled[1];
                existing.region_name = bundled[1];
                continue;
            }
            RegionLanguage rl = new RegionLanguage(lang, reg, bundled[1], bundled[1]);
            rl.mhash = null;
            registerLanguage(rl);
        }
    }

    /**
     * Returns the language codes and names shipped with the tool, as pairs
     * {code, name}.
     */
    public static String[][] getBundledLanguages() {
        return BUNDLED_LANGUAGES;
    }

    public static String getBundledLangName(String langCode) {
        if (langCode == null) {
            return null;
        }
        for (String[] bundled : BUNDLED_LANGUAGES) {
            if (bundled[0].equalsIgnoreCase(langCode)) {
                return bundled[1];
            }
        }
        return null;
    }

    public static synchronized List<Pair<String, String>> getComboChoices() {
        registerBundledLanguages();
        List<Pair<String, String>> result = new ArrayList<>();
        for (LinkedHashMap<String, RegionLanguage> langEntry : loadedLanguages.values()) {
            boolean fullName = langEntry.size() > 1;
            for (RegionLanguage regLang : langEntry.values()) {
                String name = regLang.getLangName();
                // Bundled languages have a single region, so the region name
                // would only duplicate the language name ("Русский (Русский)").
                boolean bundled = getBundledLangName(regLang.toLocaleCode()) != null;
                if (fullName && !bundled) {
                    name += " (" + regLang.getRegionName() + ")";
                }
                result.add(new Pair<>(regLang.toLocaleCode(), name));
            }
        }
        if (result.isEmpty()) {
            result.add(new Pair<>("en_US", "English"));
        }
        return result;
    }


    public static String text(String id, Object... params) throws Exception {
        String format = getFormat(id);
        return String.format(format, params);
    }

    private static String getFormat(String id) throws Exception {
        HashMap<String, String> current = dictionary;
        String format = current == null ? null : current.get(id);
        if (format == null) {
            // Fall back to the English text of the same key so a missing
            // translation never crashes a procedure.
            HashMap<String, String> english = englishDictionary;
            format = english == null ? null : english.get(id);
        }
        if (format == null) {
            throw new Exception("Missing text id:" + id);
        }
        return format;
    }

    public static void saveToXmlFile(Path filepath) throws Exception {
        DocumentBuilder builder = XmlUtils.newDocumentBuilder();
        Document doc = builder.newDocument();
        Element root = doc.createElement("strings");
        doc.appendChild(root);
        for (LRes l : LRes.values()) {
            Element el = doc.createElement(STRING_ELEMNENT_NAME);
            el.setAttribute(STRING_ID, l.getKey());
            el.setTextContent(l.toEnglish().replace("\n", "\\n"));
            root.appendChild(el);
        }
        DOMSource source = new DOMSource(doc);
        StreamResult file = new StreamResult(filepath.toFile());
        TransformerFactory transformerFactory = TransformerFactory.newInstance();
        Transformer transformer = transformerFactory.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.METHOD, "html");
        transformer.transform(source, file);
    }

    private static void loadFromInputStream(InputStream inputStream) throws Exception {
        loadFromInputStream(inputStream, false);
    }

    /**
     * Makes sure the English texts are available as a fallback for missing
     * translation keys, even when a non-English language is active.
     */
    private static synchronized void ensureEnglishDictionary() {
        if (englishDictionary != null && !englishDictionary.isEmpty()) {
            return;
        }
        // English strings live on disk in the installation (res/lang) and
        // are not shipped as a classpath resource, so try the file first and
        // the classpath afterwards.
        Path file = ResourcesManager.getLangFilePath("en_US");
        if (file != null && Files.exists(file)) {
            try (InputStream in = new FileInputStream(file.toFile())) {
                loadFromInputStream(in, true);
                return;
            } catch (Exception e) {
                Log.warn("Failed to load English fallback strings from " + file + ": " + e.getMessage());
            }
        }
        try (InputStream in = Lang.class.getResourceAsStream("/lang/en_US.xml")) {
            if (in != null) {
                loadFromInputStream(in, true);
            }
        } catch (Exception e) {
            Log.warn("Failed to load English fallback strings: " + e.getMessage());
        }
    }

    private static void loadFromInputStream(InputStream inputStream, boolean isEnglish) throws Exception {
        HashMap<String, String> target = new HashMap<>();
        DocumentBuilder builder = XmlUtils.newDocumentBuilder();
        Document doc = builder.parse(inputStream);
        NodeList els = doc.getElementsByTagName(STRING_ELEMNENT_NAME);
        for (int i = 0; i < els.getLength(); ++i) {
            Node n = els.item(i);
            if (n == null) {
                continue;
            }
            Element e;
            if (n.getNodeType() == Node.ELEMENT_NODE) {
                e = (Element) n;
            } else if (n.getNodeType() == Node.DOCUMENT_NODE) {
                // A valid XML document has a single root element that is not
                // a child of the document node in DOM: look at the document
                // element as well.
                Element root = ((Document) n).getDocumentElement();
                if (root == null) {
                    continue;
                }
                e = root;
            } else {
                continue;
            }
            String id = e.getAttribute(STRING_ID);
            String value = e.getTextContent();
            if (id == null || value == null) {
                continue;
            }
            value = value.replaceAll("\\\\n", "\n");
            target.put(id, value);
        }
        if (isEnglish) {
            englishDictionary = target;
        } else {
            dictionary = target;
        }
    }

    private static void loadFromXmlFile(Path filepath) throws Exception {
        try (InputStream inputStream = new FileInputStream(filepath.toFile())) {
            loadFromInputStream(inputStream);
        }
        Log.info("Loading language from file: " + filepath.toString());
    }

    private static void loadFromBundledResource(String langCode) throws Exception {
        String resource = "/lang/" + langCode + ".xml";
        InputStream in = Lang.class.getResourceAsStream(resource);
        if (in == null) {
            throw new Exception("Bundled lang file not found: " + resource);
        }
        try {
            loadFromInputStream(in, "en_US".equals(langCode));
        } finally {
            in.close();
        }
        Log.info("Loading bundled language: " + langCode);
    }

    public static synchronized void load() {
        // The language list is needed to resolve the system language even
        // when the online index could not be loaded at startup.
        registerBundledLanguages();
        String langCode = SettingsUtils.getLanguage();
        if (tryLoadLangCode(langCode)) {
            ensureEnglishDictionary();
            return;
        }
        RegionLanguage language = getSystemRegionLanguage();
        if (tryLoadRegionLanguage(language)) {
            ensureEnglishDictionary();
            return;
        }
        if (tryLoadLangCode("en_US")) {
            ensureEnglishDictionary();
            return;
        }
        Log.warn("Failed to load system or choice lang, switch to english");
        dictionary = null;
    }

    private static void loadLangCode(String langCode) throws Exception {
        String[] parts = langCode.split("_", 2);
        String lan = parts[0];
        String reg = parts.length > 1 ? parts[1] : null;
        RegionLanguage rl = getBestFittingRegionLanguage(lan, reg);
        String rightHash = null;
        if (rl != null) {
            lan = rl.getLangCode();
            reg = rl.getRegionCode();
            langCode = rl.toLocaleCode();
            rightHash = rl.getHash();
        }
        Path localFile = ResourcesManager.getLangFilePath(langCode);
        boolean bundled = ResourcesManager.isBundledLang(langCode);
        boolean present = Files.exists(localFile);
        if (!present && bundled) {
            // The installation directory may be read-only (for example an
            // .app bundle): load the language straight from the classpath.
            loadFromBundledResource(langCode);
            return;
        }
        if (rightHash != null && !bundled) {
            boolean needToDownload = true;
            if (present) {
                String md5 = "";
                try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(localFile.toFile()))) {
                    md5 = DigestUtils.md5Hex(in);
                }
                needToDownload = !rightHash.equalsIgnoreCase(md5);
            }
            if (needToDownload) {
                downloadLangFile(langCode, localFile);
                present = true;
            }
        }
        if (!present) {
            throw new Exception("Lang file not present and not downloadable");
        }
        loadFromXmlFile(localFile);
    }

    private static void downloadLangFile(String langCode, Path destination) throws Exception {
        Log.info("Downloading lang file: " + langCode);
        EasyResponse response = EasyHttp.get(langHost + "/" + langCode + ".xml");
        if (!response.isAllRight()) {
            throw new Exception("Failed to download the lang file: " + response.getCode());
        }
        if (destination.getParent() != null) {
            Files.createDirectories(destination.getParent());
        }
        Files.write(destination, response.getBody().getBytes(StandardCharsets.UTF_8));
    }

    private static boolean tryLoadLangCode(String langCode) {
        if (langCode == null) {
            return false;
        }
        try {
            loadLangCode(langCode);
            return true;
        } catch (Exception e) {
            Log.warn("Failed to load language: " + langCode + ": " + e.getMessage());
            return false;
        }
    }

    private static boolean tryLoadRegionLanguage(RegionLanguage language) {
        if (language == null) {
            return false;
        }
        return tryLoadLangCode(language.toLocaleCode());
    }


    public static RegionLanguage getSystemRegionLanguage() {
        Locale locale = getSystemLocale();
        if (locale == null) {
            return null;
        }
        return getBestFittingRegionLanguage(locale.getLanguage(), locale.getCountry());
    }

    private static synchronized RegionLanguage getBestFittingRegionLanguage(String lang, String region) {
        LinkedHashMap<String, RegionLanguage> regionsForLang = lang == null ? null : loadedLanguages.get(lang.toLowerCase());
        if (regionsForLang == null) {
            return null;
        }
        RegionLanguage res = region == null ? null : regionsForLang.get(region.toUpperCase());
        if (res == null) {
            res = regionsForLang.values().iterator().next();
        }
        return res;
    }

    private static Locale getSystemLocale() {
        return Locale.getDefault();
    }


    private static class RegionLanguage {
        private String lang_code, region_code, lang_name, region_name, mhash;

        public RegionLanguage(String lang_code, String region_code, String lang_name, String region_name) {
            this.lang_code = lang_code;
            this.region_code = region_code;
            this.lang_name = lang_name;
            this.region_name = region_name;
        }

        public static RegionLanguage fromJsonEntry(JSONObject object) {
            RegionLanguage res = new RegionLanguage(object.getString("langCode"), object.getString("regCode"), object.getString("langName"), object.getString("regName"));
            res.mhash = object.optString("hash", null);
            return res;
        }

        public String getRegionCode() {
            return region_code;
        }

        public String getRegionName() {
            return region_name;
        }

        public String getLangCode() {
            return lang_code;
        }

        public String getLangName() {
            return lang_name;
        }

        public String toLocaleCode() {
            return getLangCode() + "_" + getRegionCode();
        }

        public String getHash() {
            return this.mhash;
        }

        public Locale toLocale() {
            return new Locale(this.lang_code, this.region_code);
        }

        @Override
        public String toString() {
            return String.format("%s_%s (%s - %s)", lang_code, region_code, lang_name, region_name);
        }
    }
}
