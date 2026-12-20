package com.xiaomitool.v2.tasks;

import com.xiaomitool.v2.crypto.Hash;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.utility.FeedbackInputStream;
import com.xiaomitool.v2.utility.RunnableWithArg;
import com.xiaomitool.v2.utility.utils.FileUtils;
import com.xiaomitool.v2.utility.utils.SettingsUtils;
import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.io.FilenameUtils;

import java.io.*;
import java.nio.file.Files;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ExtractionTask extends Task {
    private static final int READ_BLOCK_SIZE = 16 * 1024;
    private static final int FILE_READ_BLOCK_SIZE = 128 * 1024;
    private File fileToExtract;
    private File dirExtractTo;
    private long fileSize = -1;
    private long totalRead = 0, lastTotal = 0;
    private ExtractionType type;
    private boolean keepPath;

    public ExtractionTask(UpdateListener listener, File filename, File destinationDir, ExtractionType type, boolean keepPath) {
        super(listener);
        this.fileToExtract = filename;
        this.dirExtractTo = destinationDir;
        this.type = type;
        this.keepPath = keepPath;
    }

    public ExtractionTask(UpdateListener listener, String filename, String destinationDir, ExtractionType type, boolean keepPath) {
        this(listener, new File(filename), new File(destinationDir), type, keepPath);
    }

    @Override
    protected boolean canPause() {
        return true;
    }

    @Override
    protected boolean canStop() {
        return true;
    }

    @Override
    protected boolean pauseInternal() {
        return false;
    }

    @Override
    protected boolean stopInternal() {
        return false;
    }

    @Override
    public void startInternal() {
        int index = 0;
        boolean validOutputDir = dirExtractTo != null;
        do {
            if (!validOutputDir) {
                dirExtractTo = SettingsUtils.getExtractFile(fileToExtract, index);
            }
            validOutputDir = true;
            if (dirExtractTo.exists()) {
                validOutputDir = false;
                ++index;
                String fn = getExtractionHash();
                File hashFile = new File(dirExtractTo, fn);
                if (hashFile.exists()) {
                    finished(dirExtractTo);
                    return;
                }
            }
        } while (!validOutputDir);
        try {
            Files.createDirectories(dirExtractTo.toPath());
        } catch (IOException e) {
            error(e);
            return;
        }
        fileSize = fileToExtract.length();
        setTotalSize(fileSize);
        File out = null;
        try {
            switch (type) {
                case TAR:
                    out = extractTar(keepPath);
                    break;
                case TGZ:
                    out = extractTgz(keepPath);
                    break;
                case ZIP:
                    out = extractZip(keepPath);
                    break;
                case GZIP:
                    out = extractGzip();
                    break;
                case NONE:
                    finished(fileToExtract);
                    return;
            }
        } catch (IOException e) {
            error(e);
            return;
        }
        String fn = getExtractionHash();
        File hashFile = new File(dirExtractTo, fn);
        if (!hashFile.exists()) {
            try {
                FileUtils.writeAll(hashFile, this.toString());
            } catch (IOException e) {
                Log.warn("Failed to write file " + hashFile + ": " + e.getMessage());
            }
        }
        finished(out);
    }

    private File extractGzip() throws IOException {
        File output = new File(dirExtractTo, FilenameUtils.removeExtension(fileToExtract.getName()));
        try (InputStream stream = new GZIPInputStream(new FeedbackInputStream(new BufferedInputStream(new FileInputStream(fileToExtract), FILE_READ_BLOCK_SIZE), new RunnableWithArg() {
            @Override
            public void run(Object arg) {
                onUpdateInternal((int) arg);
            }
        }));
             OutputStream ostream = new BufferedOutputStream(new FileOutputStream(output))) {
            ioRead(stream, ostream);
        }
        return output;
    }

    private File extractZip(boolean keepPath) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(new FeedbackInputStream(new BufferedInputStream(new FileInputStream(fileToExtract), FILE_READ_BLOCK_SIZE), new RunnableWithArg() {
            @Override
            public void run(Object arg) {
                onUpdateInternal((int) arg);
            }
        }))) {
            ZipEntry zipEntry;
            while (!STATUS.ABORTED.equals(status) && (zipEntry = zis.getNextEntry()) != null) {
                File newFile = resolveArchiveTarget(zipEntry.getName(), keepPath);
                if (newFile == null) {
                    continue;
                }
                if (zipEntry.isDirectory()) {
                    Files.createDirectories(newFile.toPath());
                    continue;
                }
                File parent = newFile.getParentFile();
                if (parent != null && !parent.exists()) {
                    Files.createDirectories(parent.toPath());
                }
                try (OutputStream ostream = new BufferedOutputStream(new FileOutputStream(newFile))) {
                    ioRead(zis, ostream);
                }
            }
        }
        return dirExtractTo;
    }

    private File extractTar(boolean keepPath) throws IOException {
        try (TarArchiveInputStream tarIn = new TarArchiveInputStream(new FeedbackInputStream(new BufferedInputStream(new FileInputStream(fileToExtract), FILE_READ_BLOCK_SIZE), arg -> onUpdateInternal((int) arg)))) {
            return extractTarInternal(tarIn, keepPath);
        }
    }

    private File extractTgz(boolean keepPath) throws IOException {
        try (TarArchiveInputStream tarIn = new TarArchiveInputStream(new GZIPInputStream(new FeedbackInputStream(new BufferedInputStream(new FileInputStream(fileToExtract), FILE_READ_BLOCK_SIZE), arg -> onUpdateInternal((int) arg))))) {
            return extractTarInternal(tarIn, keepPath);
        }
    }

    private File extractTarInternal(TarArchiveInputStream tarIn, boolean keepPath) throws IOException {
        ArchiveEntry entry;
        while (!STATUS.ABORTED.equals(status) && (entry = tarIn.getNextEntry()) != null) {
            File tmpFile = resolveArchiveTarget(entry.getName(), keepPath);
            if (tmpFile == null) {
                continue;
            }
            if (entry.isDirectory()) {
                Files.createDirectories(tmpFile.toPath());
                continue;
            }
            File parent = tmpFile.getParentFile();
            if (parent != null) {
                Files.createDirectories(parent.toPath());
            }
            try (OutputStream out = new BufferedOutputStream(new FileOutputStream(tmpFile))) {
                ioRead(tarIn, out);
            }
        }
        return dirExtractTo;
    }

    /**
     * Resolves an archive entry to a file inside the extraction directory.
     * Archives are untrusted input: entries containing "../" or absolute
     * paths must never be able to write outside of dirExtractTo (zip slip).
     */
    private File resolveArchiveTarget(String entryName, boolean keepPath) throws IOException {
        String relative = keepPath ? entryName : FilenameUtils.getName(entryName);
        if (relative == null || relative.isEmpty()) {
            return null;
        }
        File base = dirExtractTo.getCanonicalFile();
        File target = new File(base, relative).getCanonicalFile();
        String basePath = base.getPath();
        String targetPath = target.getPath();
        if (!targetPath.equals(basePath) && !targetPath.startsWith(basePath + File.separator)) {
            throw new IOException("Archive entry escapes extraction directory: " + entryName);
        }
        return target;
    }

    private void ioRead(InputStream stream, OutputStream ostream) throws IOException {
        byte[] buffer = new byte[READ_BLOCK_SIZE];
        int read;
        while (!STATUS.ABORTED.equals(status) && (read = stream.read(buffer)) > 0) {
            while (STATUS.PAUSED.equals(status) && !STATUS.ABORTED.equals(status)) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Extraction interrupted", e);
                }
            }
            if (STATUS.ABORTED.equals(status)) {
                break;
            }
            ostream.write(buffer, 0, read);
        }
    }

    private void onUpdateInternal(int read) {
        totalRead += read;
        if (totalRead - lastTotal > 1024 * 1024) {
            update(totalRead);
            lastTotal = totalRead;
        }
    }

    private String getExtractionHash() {
        String toHash = fileToExtract.toString() + type.toString() + fileToExtract.length();
        return "." + Hash.md5Hex(toHash);
    }

    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();
        String n = System.lineSeparator();
        try {
            builder.append("Extraction entry").append(n).append("Input file: ").append(fileToExtract.toString()).append(n).append("Output dir: ").append(dirExtractTo.toString()).append(n).append("Extraction type: ").append(type.toString()).append(n).append("File size: ").append(fileToExtract.length());
        } catch (Throwable t) {
            return "Extraction entry" + n + "Failed to get all info: " + t.getMessage();
        }
        return builder.toString();
    }

    public enum ExtractionType {
        GZIP,
        ZIP,
        TAR,
        TGZ,
        NONE
    }
}
