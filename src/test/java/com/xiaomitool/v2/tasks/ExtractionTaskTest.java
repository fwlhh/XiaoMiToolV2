package com.xiaomitool.v2.tasks;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ExtractionTaskTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private File zipWith(String name, String content) throws Exception {
        File zip = new File(tmp.getRoot(), name + ".zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("dir/file.txt"));
            out.write("hello".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        return zip;
    }

    @Test
    public void extractsRegularZip() throws Exception {
        File zip = zipWith("good", "hello");
        File dest = new File(tmp.getRoot(), "out-good");
        ExtractionTask task = new ExtractionTask(new UpdateListener.Debug(), zip, dest, ExtractionTask.ExtractionType.ZIP, true);
        task.startInternal();
        assertNull(task.getError());
        assertTrue(task.isFinished());
        assertEquals("hello", new String(Files.readAllBytes(new File(dest, "dir/file.txt").toPath()), StandardCharsets.UTF_8));
    }

    @Test
    public void rejectsZipEntryEscapingDestination() throws Exception {
        File zip = new File(tmp.getRoot(), "evil.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("../escape.txt"));
            out.write("evil".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        File dest = new File(tmp.getRoot(), "out-evil");
        ExtractionTask task = new ExtractionTask(new UpdateListener.Debug(), zip, dest, ExtractionTask.ExtractionType.ZIP, true);
        task.startInternal();
        assertNotNull(task.getError());
        assertFalse(new File(tmp.getRoot(), "escape.txt").exists());
        assertFalse(new File(tmp.getRoot().getParentFile(), "escape.txt").exists());
    }

    @Test
    public void basenameModeIgnoresArchiveDirectoriesSafely() throws Exception {
        File zip = new File(tmp.getRoot(), "nested.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("../../inside/file.txt"));
            out.write("data".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        File dest = new File(tmp.getRoot(), "out-nested");
        ExtractionTask task = new ExtractionTask(new UpdateListener.Debug(), zip, dest, ExtractionTask.ExtractionType.ZIP, false);
        task.startInternal();
        assertNull(task.getError());
        Path extracted = new File(dest, "file.txt").toPath();
        assertTrue(Files.exists(extracted));
        assertEquals("data", new String(Files.readAllBytes(extracted), StandardCharsets.UTF_8));
    }
}
