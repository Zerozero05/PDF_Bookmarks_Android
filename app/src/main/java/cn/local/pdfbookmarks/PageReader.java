package cn.local.pdfbookmarks;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.IOException;

/** Confined to the preview executor. Only one PDF and one page can be open at a time. */
final class PageReader implements AutoCloseable {
    private static final int FULL_PIXELS = 4_000_000;
    private static final int PANE_PIXELS = 2_000_000;
    private PdfRenderer renderer;
    private File document;

    Bitmap render(File source, int number, boolean full) throws IOException {
        if (!source.equals(document)) {
            close();
            ParcelFileDescriptor fd = ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY);
            try {
                renderer = new PdfRenderer(fd); // Renderer owns the descriptor after successful construction.
                document = source;
            } catch (IOException | RuntimeException failure) {
                fd.close();
                throw failure;
            }
        }
        try (PdfRenderer.Page page = renderer.openPage(number - 1)) {
            int width = full ? 1400 : 1120;
            int limit = full ? FULL_PIXELS : PANE_PIXELS;
            int height = Math.max(1, Math.round(width * (float) page.getHeight() / page.getWidth()));
            if ((long) width * height > limit) {
                double scale = Math.sqrt((double) limit / ((long) width * height));
                width = Math.max(1, (int) (width * scale));
                height = Math.max(1, Math.min(limit / width, (int) (height * scale)));
            }
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            try {
                bitmap.eraseColor(Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bitmap;
            } catch (RuntimeException | OutOfMemoryError failure) {
                bitmap.recycle();
                throw failure;
            }
        }
    }

    @Override public void close() {
        if (renderer != null) {
            renderer.close();
            renderer = null;
            document = null;
        }
    }
}
