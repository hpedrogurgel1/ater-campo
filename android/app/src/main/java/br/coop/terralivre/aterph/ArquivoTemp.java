package br.coop.terralivre.aterph;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Dá à câmera do celular um lugar para gravar a foto (content://br.coop.terralivre.aterph.temp/foto_X.jpg),
 * dentro da pasta cache/camera do app. Só arquivos com nome simples, sem subpastas.
 */
public class ArquivoTemp extends ContentProvider {
    File arquivo(Uri u) throws FileNotFoundException {
        String nome = u.getLastPathSegment();
        if (nome == null || !nome.matches("foto_\\d+\\.jpg")) throw new FileNotFoundException();
        File dir = new File(getContext().getCacheDir(), "camera");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, nome);
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri u, String modo) throws FileNotFoundException {
        int m = modo.contains("w") ? ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE
                                   : ParcelFileDescriptor.MODE_READ_ONLY;
        return ParcelFileDescriptor.open(arquivo(u), m);
    }

    @Override public String getType(Uri u) { return "image/jpeg"; }

    @Override
    public Cursor query(Uri u, String[] col, String sel, String[] args, String ordem) {
        try {
            File f = arquivo(u);
            MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
            c.addRow(new Object[]{f.getName(), f.length()});
            return c;
        } catch (FileNotFoundException e) { return null; }
    }

    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
