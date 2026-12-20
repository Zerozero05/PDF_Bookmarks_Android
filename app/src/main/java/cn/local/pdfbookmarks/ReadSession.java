package cn.local.pdfbookmarks;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.UUID;

/** Only owns the two private cache files created for a single read, never input URIs or backups. */
final class ReadSession {
    final File source, ready;
    private static final String WORK_PREFIX = ".pdf-bookmarks-read-";
    private static final String OWNER = WORK_PREFIX + UUID.randomUUID();
    private final File directory;

    ReadSession(File cache) throws IOException {
        directory = Files.createTempDirectory(cache.getCanonicalFile().toPath(), "read-").toFile();
        Files.createFile(new File(directory, OWNER).toPath());
        source = new File(directory, "source.pdf");
        ready = new File(directory, "ready.pdf");
    }

    /** A process death skips onDestroy. The single-process app never resumes a cached PDF by path.
     * Only reclaim this version's marked, abandoned pairs. Drafts, imports and recovery pins live elsewhere. */
    static void releaseAbandoned(File cache) {
        File[] folders = cache.listFiles((parent, name) -> name.matches("read-[0-9]+"));
        if (folders == null) return;
        for (File folder : folders) {
            if (!Files.isDirectory(folder.toPath(), LinkOption.NOFOLLOW_LINKS)) continue;
            File[] entries = folder.listFiles();
            if (entries == null || entries.length > 3) continue;
            File marker = null;
            boolean known = true;
            for (File entry : entries) {
                String name = entry.getName();
                if (!Files.isRegularFile(entry.toPath(), LinkOption.NOFOLLOW_LINKS)) { known = false; break; }
                if (name.equals("source.pdf") || name.equals("ready.pdf")) continue;
                if (marker != null || name.equals(OWNER) || entry.length() != 0
                        || !name.matches("\\.pdf-bookmarks-read-[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
                    known = false; break;
                }
                marker = entry;
            }
            if (!known || marker == null) continue;
            for (File entry : entries) if (entry != marker) removeOwnedFile(entry);
            finishFolder(folder, marker);
        }
    }

    // Only private, same-volume work files may move. An Android app can be denied
    // hard links even on the same volume. Never fall back to copying the full book.
    private static final String UUID_PDF = "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.pdf";

    static boolean validRecoveryName(String name) {
        return name.matches("(?:work-)?" + UUID_PDF);
    }

    static boolean isWorkPath(File files, File pin) throws IOException {
        if (!pin.getName().matches("work-" + UUID_PDF)) return false;
        File expected = new File(new File(files.getCanonicalFile(), "pdf-backups"), pin.getName());
        return expected.equals(pin.getAbsoluteFile()) && expected.equals(pin.getCanonicalFile());
    }

    interface PinJournal { void record(File pin) throws IOException; }

    File pinSource(File files, PinJournal journal) throws IOException {
        File parent = new File(files.getCanonicalFile(), "pdf-backups");
        if ((!parent.isDirectory() && !parent.mkdirs()) || !parent.equals(parent.getCanonicalFile())
                || !directory.equals(directory.getCanonicalFile())
                || !Files.isRegularFile(source.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("无法锁定本次读取的原文件，请重新读取。");
        }
        File target = new File(parent, "work-" + UUID.randomUUID() + ".pdf");
        if (!Files.notExists(target.toPath(), LinkOption.NOFOLLOW_LINKS)) throw new IOException("临时原件位置不可用。");
        // Durable record first. A crash before the move leaves the original document untouched.
        journal.record(target);
        try {
            Files.move(source.toPath(), target.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | UnsupportedOperationException unavailable) {
            throw new IOException("无法保护中断恢复所需的原件。未替换 PDF，可另存到新位置。", unavailable);
        }
        return target;
    }

    /** A legacy backup, an alias and a changed PDF must never be retired as a work file. */
    static void releaseRestored(File files, File pin, String recorded, String expected,
                                String restoredHash, String privateHash) throws IOException {
        if (!isWorkPath(files, pin) || !pin.getAbsolutePath().equals(recorded)
                || !Files.isRegularFile(pin.toPath(), LinkOption.NOFOLLOW_LINKS)
                || expected == null || !expected.matches("[a-f0-9]{64}") || !expected.equals(restoredHash)
                || !expected.equals(privateHash)) {
            throw new IOException("本次临时原件或恢复内容已变化，已保留。");
        }
        Files.delete(pin.toPath());
    }

    void discardOutput() {
        if (Files.isDirectory(directory.toPath(), LinkOption.NOFOLLOW_LINKS)) removeOwnedFile(ready);
    }

    void retire(boolean preserveReady) {
        if (!Files.isDirectory(directory.toPath(), LinkOption.NOFOLLOW_LINKS)) return;
        removeOwnedFile(source);
        if (!preserveReady) removeOwnedFile(ready);
        finishFolder(directory, new File(directory, OWNER));
    }

    private static void finishFolder(File folder, File marker) {
        // A retained output, interrupted removal or unfamiliar entry keeps its parent intact.
        if (new File(folder, "ready.pdf").exists() || new File(folder, "source.pdf").exists()) return;
        removeOwnedFile(marker);
        folder.delete();
    }

    private static void removeOwnedFile(File file) {
        if (Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)) file.delete();
    }
}
