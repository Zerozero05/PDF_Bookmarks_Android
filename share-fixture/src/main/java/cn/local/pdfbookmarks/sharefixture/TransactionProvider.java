package cn.local.pdfbookmarks.sharefixture;

import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsProvider;
import android.provider.DocumentsContract.Document;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Test APK only. Every grant starts a new, bounded synthetic folder; no device storage roots. */
public final class TransactionProvider extends DocumentsProvider {
    static final String AUTHORITY = "cn.local.pdfbookmarks.sharefixture.transactions";
    private static final String RUN = "[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}";
    private static final String PDF = ".note_test.pdf";
    private static final String STAGE = "pdf-bookmarks-" + RUN + "-staged\\.pdf";
    private static final String OLD = "pdf-bookmarks-" + RUN + "-backup\\.pdf";
    private static final String GUARD = "untouched.txt";

    static Uri prepare(Context context, String run) throws IOException {
        if (!run.matches(RUN)) throw new IOException("Invalid test id");
        File root = new File(context.getFilesDir(), run);
        if (!root.mkdir()) throw new IOException("Fresh synthetic folder required");
        try (FileOutputStream guard = new FileOutputStream(new File(root, GUARD))) {
            guard.write("never modify".getBytes(StandardCharsets.UTF_8));
        }
        PdfDocument pdf = new PdfDocument();
        try (FileOutputStream out = new FileOutputStream(new File(root, PDF))) {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            for (int page = 1; page <= 5; page++) {
                PdfDocument.Page sheet = pdf.startPage(new PdfDocument.PageInfo.Builder(420, 594, page).create());
                paint.setColor(Color.rgb(35, 57, 92)); paint.setTextSize(22);
                sheet.getCanvas().drawText("目录核对示例", 32, 60, paint);
                paint.setTextSize(14);
                sheet.getCanvas().drawText("第 " + page + " 页", 32, 114, paint);
                paint.setColor(Color.rgb(248, 185, 88));
                sheet.getCanvas().drawRect(32, 80, 388, 83, paint);
                pdf.finishPage(sheet);
            }
            pdf.writeTo(out); out.getFD().sync();
        } finally { pdf.close(); }
        return DocumentsContract.buildTreeDocumentUri(AUTHORITY, run);
    }

    private static FileNotFoundException denied() { return new FileNotFoundException("Outside isolated SAF fixture"); }

    private File file(String id, boolean exists) throws FileNotFoundException {
        String[] parts = id.split("/", -1);
        if (!parts[0].matches(RUN) || parts.length > 2) throw denied();
        File root = new File(getContext().getFilesDir(), parts[0]);
        if (!root.isDirectory()) throw denied();
        if (parts.length == 1) return root;
        String name = parts[1];
        if (!(PDF.equals(name) || GUARD.equals(name) || name.matches(STAGE) || name.matches(OLD))) throw denied();
        File entry = new File(root, name);
        if (exists && !entry.isFile()) throw denied();
        return entry;
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor queryRoots(String[] projection) {
        return new MatrixCursor(projection == null ? new String[]{DocumentsContract.Root.COLUMN_ROOT_ID} : projection);
    }
    private MatrixCursor cursor(String[] projection) {
        return new MatrixCursor(projection == null ? new String[]{Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS, Document.COLUMN_SIZE} : projection);
    }
    private void row(MatrixCursor cursor, String id) throws FileNotFoundException {
        File f = file(id, true);
        boolean folder = f.isDirectory(), guard = GUARD.equals(f.getName());
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : cursor.getColumnNames()) {
            switch (column) {
                case Document.COLUMN_DOCUMENT_ID: row.add(id); break;
                case Document.COLUMN_DISPLAY_NAME: row.add(f.getName()); break;
                case Document.COLUMN_MIME_TYPE: row.add(folder ? Document.MIME_TYPE_DIR : guard ? "text/plain" : "application/pdf"); break;
                case Document.COLUMN_SIZE: row.add(f.length()); break;
                case Document.COLUMN_FLAGS: row.add(folder ? Document.FLAG_DIR_SUPPORTS_CREATE : guard ? 0 :
                        Document.FLAG_SUPPORTS_RENAME | Document.FLAG_SUPPORTS_WRITE | Document.FLAG_SUPPORTS_DELETE); break;
                default: row.add(null);
            }
        }
    }
    @Override public Cursor queryDocument(String id, String[] projection) throws FileNotFoundException {
        MatrixCursor result = cursor(projection); row(result, id); return result;
    }
    @Override public Cursor queryChildDocuments(String id, String[] projection, String order) throws FileNotFoundException {
        String[] names = file(id, true).list();
        if (names == null) throw denied();
        MatrixCursor result = cursor(projection);
        for (String name : names) row(result, id + "/" + name);
        return result;
    }
    @Override public boolean isChildDocument(String parent, String child) {
        return parent.matches(RUN) && child.startsWith(parent + "/") && child.lastIndexOf('/') == parent.length();
    }
    @Override public DocumentsContract.Path findDocumentPath(String parent, String child) throws FileNotFoundException {
        file(child, true);
        if (parent != null && !parent.equals(child) && !isChildDocument(parent, child)) throw denied();
        return new DocumentsContract.Path(null, Arrays.asList(child.split("/").length == 1 ?
                new String[]{child} : new String[]{child.substring(0, child.indexOf('/')), child}));
    }
    @Override public String createDocument(String id, String type, String name) throws FileNotFoundException {
        if (!"application/pdf".equals(type) || !name.matches(STAGE)) throw denied();
        String child = id + "/" + name;
        try {
            if (!file(child, false).createNewFile()) throw denied();
        } catch (IOException failure) { throw denied(); }
        return child;
    }
    @Override public ParcelFileDescriptor openDocument(String id, String mode, CancellationSignal signal) throws FileNotFoundException {
        if (signal != null) signal.throwIfCanceled();
        File entry = file(id, true);
        if ("r".equals(mode)) return ParcelFileDescriptor.open(entry, ParcelFileDescriptor.MODE_READ_ONLY);
        if (!"w".equals(mode) || !entry.getName().matches(STAGE) || entry.length() != 0) throw denied();
        return ParcelFileDescriptor.open(entry, ParcelFileDescriptor.MODE_WRITE_ONLY);
    }
    @Override public synchronized String renameDocument(String id, String name) throws FileNotFoundException {
        File from = file(id, true);
        if (!(PDF.equals(from.getName()) && name.matches(OLD))
                && !((from.getName().matches(STAGE) || from.getName().matches(OLD)) && PDF.equals(name))) throw denied();
        String target = id.substring(0, id.indexOf('/') + 1) + name;
        File to = file(target, false);
        if (to.exists() || !from.renameTo(to)) throw denied();
        return target;
    }
    @Override public void deleteDocument(String id) throws FileNotFoundException {
        File old = file(id, true);
        if (!old.getName().matches(OLD) || !new File(old.getParentFile(), PDF).isFile() || !old.delete()) throw denied();
    }
}
