package com.xiaomitool.v2.utility.utils;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class FileUtilsTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void readWriteRoundTripUsesInternalUtf8Charset() throws Exception {
        File file = new File(tmp.getRoot(), "unicode.txt");
        String text = "привет\n世界\n";
        FileUtils.writeAll(file, text);
        assertEquals(text, FileUtils.readAll(file));
        assertEquals(text, new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
    }

    @Test
    public void searchFileHonoursCaseSensitivity() throws Exception {
        Path dir = tmp.newFolder("search").toPath();
        Files.write(dir.resolve("Alpha.txt"), new byte[]{1});
        Files.write(dir.resolve("beta.TXT"), new byte[]{2});

        assertNotNull(FileUtils.searchFile(dir, "Alpha.txt", true, 1));
        assertNull(FileUtils.searchFile(dir, "alpha.txt", true, 1));
        assertNotNull(FileUtils.searchFile(dir, "alpha.txt", false, 1));
        assertNotNull(FileUtils.searchFile(dir, "beta.txt", false, 1));
        assertNull(FileUtils.searchFile(dir, "beta.txt", true, 1));
    }
}
