package cn.local.pdfbookmarks;

import java.io.File;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ReadSessionTest {
    @Rule public TemporaryFolder cache = new TemporaryFolder();

    @Test public void aCancelledReadCannotTouchAnotherSessionOrFile() throws Exception {
        ReadSession first = new ReadSession(cache.getRoot()), second = new ReadSession(cache.getRoot());
        assertNotEquals(first.source, second.source);
        assertTrue(first.source.createNewFile());
        assertTrue(second.source.createNewFile());
        File unrelated = cache.newFile("user.pdf");
        first.retire(false);
        first.retire(false);
        assertFalse(first.source.getParentFile().exists());
        assertTrue(second.source.exists());
        assertTrue(unrelated.isFile());
    }

    @Test public void stagedOutputAndUnrecognizedFilesRemainIntact() throws Exception {
        ReadSession session = new ReadSession(cache.getRoot());
        Files.write(session.source.toPath(), new byte[]{1,2});
        Files.write(session.ready.toPath(), new byte[]{3,4});
        File unknown = new File(session.ready.getParentFile(), "untouched");
        assertTrue(unknown.createNewFile());
        session.retire(true);
        assertFalse(session.source.exists());
        assertArrayEquals(new byte[]{3,4}, Files.readAllBytes(session.ready.toPath()));
        session.retire(false);
        assertFalse(session.ready.exists());
        assertTrue(unknown.isFile());
    }

    @Test public void recoveryPinUsesSameStorageAndSurvivesCacheEviction() throws Exception {
        ReadSession session = new ReadSession(cache.getRoot());
        File files = cache.newFolder("files");
        byte[] original = {8, 9, 10};
        Files.write(session.source.toPath(), original);
        Object key = Files.readAttributes(session.source.toPath(),
                java.nio.file.attribute.BasicFileAttributes.class).fileKey();
        File[] recorded = new File[1];
        File pin = session.pinSource(files, target -> {
            assertTrue(session.source.isFile());
            assertFalse(target.exists());
            recorded[0] = target;
        });
        assertEquals(recorded[0], pin);
        assertFalse(session.source.exists());
        assertTrue(ReadSession.isWorkPath(files, pin));
        assertTrue(ReadSession.validRecoveryName(pin.getName()));
        if (key != null) assertEquals(key, Files.readAttributes(pin.toPath(),
                java.nio.file.attribute.BasicFileAttributes.class).fileKey());
        assertEquals(new File(files.getCanonicalFile(), "pdf-backups"), pin.getParentFile());
        session.retire(false);
        assertFalse(session.source.exists());
        assertArrayEquals(original, Files.readAllBytes(pin.toPath()));
        assertTrue(pin.delete());
        assertEquals(0, pin.getParentFile().list().length);
    }

    @Test public void journalFailureCannotMoveReadInputOrTouchOriginal() throws Exception {
        ReadSession session = new ReadSession(cache.getRoot());
        File files = cache.newFolder("files");
        byte[] original = {2,4,6};
        Files.write(session.source.toPath(), original);
        assertThrows(java.io.IOException.class, () -> session.pinSource(files, target -> {
            throw new java.io.IOException("journal unavailable");
        }));
        assertArrayEquals(original, Files.readAllBytes(session.source.toPath()));
        assertEquals(0, new File(files, "pdf-backups").list().length);
    }

    @Test public void verifiedRestorationReleasesOnlyTheRecordedWorkingFile() throws Exception {
        ReadSession session = new ReadSession(cache.getRoot());
        File files = cache.newFolder("files");
        byte[] data = {4,5,6};
        Files.write(session.source.toPath(), data);
        File work = session.pinSource(files, target -> {});
        File sibling = new File(work.getParentFile(), "work-" + java.util.UUID.randomUUID() + ".pdf");
        Files.write(sibling.toPath(), data);
        File legacy = new File(work.getParentFile(), java.util.UUID.randomUUID() + ".pdf");
        Files.write(legacy.toPath(), data);
        File elsewhere = new File(cache.newFolder("other"), work.getName());
        Files.write(elsewhere.toPath(), data);
        assertTrue(ReadSession.validRecoveryName(legacy.getName()));
        assertFalse(ReadSession.validRecoveryName("archive-" + work.getName()));
        assertFalse(ReadSession.isWorkPath(files, legacy));
        String expected = String.format("%064x", 2), other = String.format("%064x", 3);
        for (File wrong : new File[]{legacy,elsewhere}) {
            assertThrows(java.io.IOException.class, () ->
                    ReadSession.releaseRestored(files, wrong, wrong.getAbsolutePath(), expected, expected, expected));
        }
        String key = work.getAbsolutePath();
        assertThrows(java.io.IOException.class, () ->
                ReadSession.releaseRestored(files, sibling, key, expected, expected, expected));
        assertThrows(java.io.IOException.class, () ->
                ReadSession.releaseRestored(files, work, key, expected, other, expected));
        assertThrows(java.io.IOException.class, () ->
                ReadSession.releaseRestored(files, work, key, expected, expected, other));
        assertThrows(java.io.IOException.class, () ->
                ReadSession.releaseRestored(files, work, key, "", "", ""));
        assertArrayEquals(data, Files.readAllBytes(work.toPath()));
        ReadSession.releaseRestored(files, work, key, expected, expected, expected);
        assertFalse(work.exists());
        for (File kept : new File[]{legacy,elsewhere,sibling}) {
            assertArrayEquals(data, Files.readAllBytes(kept.toPath()));
        }
    }

    @Test public void cannotPinAbsentOrWrongKindOfWorkingFile() throws Exception {
        ReadSession session = new ReadSession(cache.getRoot());
        File files = cache.newFolder("files");
        assertThrows(java.io.IOException.class, () -> session.pinSource(files, target -> fail("Invalid input must not be journaled")));
        assertTrue(session.source.mkdir());
        assertThrows(java.io.IOException.class, () -> session.pinSource(files, target -> fail("Invalid input must not be journaled")));
        assertEquals(0, new File(files, "pdf-backups").list().length);
    }

    @Test public void coldLaunchReclaimsOnlyPreviousOwnedCacheAndKeepsRecoveryLink() throws Exception {
        ReadSession live = new ReadSession(cache.getRoot());
        Files.write(live.source.toPath(), new byte[]{1});
        File previous = cache.newFolder("read-100000");
        assertTrue(new File(previous, ".pdf-bookmarks-read-" + java.util.UUID.randomUUID()).createNewFile());
        File source = new File(previous, "source.pdf");
        Files.write(source.toPath(), new byte[]{2,3});
        assertTrue(new File(previous, "ready.pdf").createNewFile());
        File pin = new File(cache.newFolder("pdf-backups"), "original.pdf");
        Files.createLink(pin.toPath(), source.toPath());
        ReadSession.releaseAbandoned(cache.getRoot());
        ReadSession.releaseAbandoned(cache.getRoot());
        assertFalse(previous.exists());
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(live.source.toPath()));
        assertArrayEquals(new byte[]{2,3}, Files.readAllBytes(pin.toPath()));
    }

    @Test public void coldLaunchSkipsUnmarkedAmbiguousAndUnexpectedEntries() throws Exception {
        for (int i=0; i<5; i++) {
            File previous = cache.newFolder("read-20" + i);
            File source = new File(previous, "source.pdf");
            assertTrue(source.createNewFile());
            if (i != 0) {
                File marker = new File(previous, ".pdf-bookmarks-read-" + java.util.UUID.randomUUID());
                assertTrue(marker.createNewFile());
                if (i == 1) assertTrue(new File(previous, "notes.txt").createNewFile());
                if (i == 2) assertTrue(new File(previous, "ready.pdf").mkdir());
                if (i == 3) Files.write(marker.toPath(), new byte[]{5});
                if (i == 4) assertTrue(new File(previous, ".pdf-bookmarks-read-" + java.util.UUID.randomUUID()).createNewFile());
            }
            ReadSession.releaseAbandoned(cache.getRoot());
            assertTrue(source.exists());
        }
    }

    @Test public void aDirectoryWithAFileNameIsNeverRecursivelyRemoved() throws Exception {
        ReadSession session = new ReadSession(cache.getRoot());
        assertTrue(session.source.mkdir());
        File child = new File(session.source, "kept");
        assertTrue(child.createNewFile());
        session.retire(false);
        assertTrue(child.exists());
    }
}
