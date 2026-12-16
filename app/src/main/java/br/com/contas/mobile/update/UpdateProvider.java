package br.com.contas.mobile.update;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

public final class UpdateProvider extends ContentProvider {
    public static File file(Context context) { return new File(context.getFilesDir(),"contas-update.apk"); }
    public static Uri uri(Context context) {
        return new Uri.Builder().scheme("content").authority(context.getPackageName()+".updates")
                .appendPath("update.apk").build();
    }
    private File resolve(Uri uri) {
        if (!uri(context()).equals(uri)) throw new IllegalArgumentException("URI inválida.");
        return file(context());
    }
    private Context context() {
        Context c=getContext(); if(c==null) throw new IllegalStateException(); return c;
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { resolve(uri); return "application/vnd.android.package-archive"; }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        if(!"r".equals(mode)) throw new FileNotFoundException("Somente leitura.");
        return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort) {
        File f=resolve(uri);
        String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor result=new MatrixCursor(columns,1);
        Object[] row=new Object[columns.length];
        for(int i=0;i<columns.length;i++) {
            if(OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i]="contas-update.apk";
            else if(OpenableColumns.SIZE.equals(columns[i])) row[i]=f.length();
        }
        result.addRow(row); return result;
    }
    @Override public Uri insert(Uri uri,ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri,String selection,String[] args) { throw new UnsupportedOperationException(); }
}
