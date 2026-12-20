package com.xiaomitool.v2.apk;

import com.xiaomitool.v2.utility.utils.XmlUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.ParserConfigurationException;
import java.io.InputStream;

public class ApkManifestParser {
    private Document document;

    public void open(InputStream source) throws Exception {
        this.document = this.getDocBuilder().parse(source);
    }

    private DocumentBuilder getDocBuilder() throws ParserConfigurationException {
        return XmlUtils.newDocumentBuilder();
    }

    private Element getRoot() {
        return this.document.getDocumentElement();
    }

    public String getPackageName() {
        Element element = getRoot();
        if (element == null) {
            return null;
        }
        return element.getAttribute("package");
    }
}
