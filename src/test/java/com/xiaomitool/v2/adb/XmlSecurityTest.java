package com.xiaomitool.v2.adb;

import com.xiaomitool.v2.utility.utils.XmlUtils;
import org.junit.Test;
import org.xml.sax.InputSource;

import java.io.StringReader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class XmlSecurityTest {
    @Test
    public void parsesNormalAdbFeaturesXml() throws Exception {
        String xml = "<features><feature name=\"shell_v2\"/><feature name=\"cmd\"/></features>";
        assertEquals(2, AdbUtils.parseFeaturesFile(xml).size());
    }

    @Test
    public void rejectsDoctypeAndExternalEntities() {
        String xxe = "<!DOCTYPE features [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
                + "<features><feature name=\"a\">&xxe;</feature></features>";
        assertThrows(Exception.class, () -> XmlUtils.newDocumentBuilder().parse(new InputSource(new StringReader(xxe))));
        assertThrows(Exception.class, () -> AdbUtils.parseFeaturesFile(xxe));
    }
}
