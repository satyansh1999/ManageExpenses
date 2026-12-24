package androidsamples.java.ManageExpenses.testing;

import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import androidx.annotation.NonNull;
import androidx.test.core.app.ApplicationProvider;

import org.robolectric.Robolectric;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * The file app of a phone, with one folder. The ids of its files are their names. Not a real
 * DocumentsProvider, because Robolectric cannot query one.
 */
public class FakeFolder extends ContentProvider {
    static final String AUTHORITY = "test.documents";
    private static final String ROOT = "root";

    public final File directory =
        new File(ApplicationProvider.getApplicationContext().getCacheDir(), "chosen folder");
    /** The user has deleted the folder, or taken out the memory card. */
    public boolean gone;
    /** Creating files fails. */
    public boolean readOnly;
    /** Writing to files fails. */
    public boolean broken;
    /** Whether someone has looked at what is in the folder. */
    public boolean wasListed;

    public static FakeFolder create() {
        ProviderInfo info = new ProviderInfo();
        info.authority = AUTHORITY;
        info.exported = true;
        info.grantUriPermissions = true;
        FakeFolder folder = Robolectric.buildContentProvider(FakeFolder.class).create(info).get();
        folder.directory.mkdirs();
        return folder;
    }

    public static Uri uri() {
        return DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT);
    }

    /** As the system does when the user takes the permission back. */
    public static void takeBackPermission() {
        ContentResolver resolver = ApplicationProvider.getApplicationContext().getContentResolver();
        resolver.releasePersistableUriPermission(uri(), Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
    }

    /** The names of the files, sorted. */
    public String[] names() {
        String[] names = directory.list();
        Arrays.sort(names);
        return names;
    }

    public void put(String name, String content) throws IOException {
        Files.write(new File(directory, name).toPath(), content.getBytes());
    }

    private File file(String id) throws FileNotFoundException {
        if (gone) throw new FileNotFoundException("no folder");
        File file = id.equals(ROOT) ? directory : new File(directory, id);
        if (!file.exists()) throw new FileNotFoundException(id);
        return file;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    private static String id(Uri document) {
        return DocumentsContract.getDocumentId(document);
    }

    @Override
    public Cursor query(@NonNull Uri uri, String[] projection, String selection, String[] arguments,
                        String order) {
        MatrixCursor cursor = new MatrixCursor(projection);
        if (uri.getLastPathSegment().equals("children")) {
            wasListed = true;
            return cursor;
        }
        File file;
        try {
            file = file(id(uri));
        } catch (FileNotFoundException e) {
            throw new IllegalArgumentException(e); // as a real one does
        }
        cursor.newRow().add(Document.COLUMN_DISPLAY_NAME, file.getName())
            .add(Document.COLUMN_SIZE, file.length());
        return cursor;
    }

    /** Creates and deletes files. */
    @Override
    public Bundle call(@NonNull String method, String argument, Bundle extras) {
        Uri uri = extras.getParcelable("uri");
        Bundle result = new Bundle();
        try {
            File file = file(id(uri));
            if (method.equals("android:deleteDocument")) {
                if (!file.delete()) throw new IllegalStateException();
            } else if (method.equals("android:createDocument")) {
                String name = extras.getString(Document.COLUMN_DISPLAY_NAME);
                if (readOnly || !new File(directory, name).createNewFile()) {
                    throw new IllegalStateException("Cannot create " + name);
                }
                result.putParcelable("uri", DocumentsContract.buildDocumentUriUsingTree(uri, name));
            } else {
                throw new UnsupportedOperationException(method);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return result;
    }

    @Override
    public ParcelFileDescriptor openFile(@NonNull Uri uri, @NonNull String mode)
        throws FileNotFoundException {
        if (broken && mode.contains("w")) throw new FileNotFoundException("broken");
        return ParcelFileDescriptor.open(file(id(uri)), ParcelFileDescriptor.parseMode(mode));
    }

    @Override
    public String getType(@NonNull Uri uri) {
        return null;
    }

    @Override
    public Uri insert(@NonNull Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(@NonNull Uri uri, String selection, String[] arguments) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(@NonNull Uri uri, ContentValues values, String selection,
                      String[] arguments) {
        throw new UnsupportedOperationException();
    }
}
