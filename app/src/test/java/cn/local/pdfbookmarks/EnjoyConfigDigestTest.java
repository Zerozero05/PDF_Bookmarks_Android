package cn.local.pdfbookmarks;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Random;

import static org.junit.Assert.*;

public class EnjoyConfigDigestTest {
    private static final int LIMIT = 4 * 1024 * 1024;

    @Test public void exactLimitAndShortProviderReadsPreserveBytesAndDigest() throws Exception {
        for (int length : new int[]{0, 1, 8191, 65537, LIMIT}) {
            byte[] source = new byte[length];
            new Random(length).nextBytes(source);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            String expected = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
            InputStream shortReads = new ByteArrayInputStream(source) {
                @Override public int read(byte[] b, int offset, int length) {
                    return super.read(b, offset, Math.min(length, 137));
                }
            };
            assertEquals(expected, EnjoyDirectorySync.hash(shortReads, LIMIT, output));
            assertArrayEquals(source, output.toByteArray());
            assertEquals(expected, EnjoyDirectorySync.hash(new ByteArrayInputStream(source), LIMIT, null));
            if (length > 0) {
                source[length - 1] ^= 1;
                assertNotEquals(expected, EnjoyDirectorySync.hash(new ByteArrayInputStream(source), LIMIT, null));
            }
        }
    }

    @Test public void oversizedInitialAndRepeatedReadsAreBothRejected() {
        byte[] oversized = new byte[LIMIT+1];
        for (ByteArrayOutputStream captured : new ByteArrayOutputStream[]{null, new ByteArrayOutputStream()}) {
            IOException ex = assertThrows(IOException.class, () ->
                    EnjoyDirectorySync.hash(new ByteArrayInputStream(oversized), LIMIT, captured));
            assertTrue(ex.getMessage().contains("4MB"));
            if (captured != null) assertTrue(captured.size() <= LIMIT);
        }
    }

    @Test public void interruptionsAndProviderFailuresCannotLookLikeValidDigests() {
        Thread.currentThread().interrupt();
        try {
            IOException stopped = assertThrows(IOException.class, () ->
                    EnjoyDirectorySync.hash(new ByteArrayInputStream(new byte[]{1}), LIMIT, null));
            assertTrue(stopped.getMessage().contains("中断"));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
        IOException failure = new IOException("fixture stream error");
        InputStream broken = new InputStream() {
            @Override public int read() throws IOException { throw failure; }
        };
        assertSame(failure, assertThrows(IOException.class, () -> EnjoyDirectorySync.hash(broken, LIMIT, null)));
    }
}
