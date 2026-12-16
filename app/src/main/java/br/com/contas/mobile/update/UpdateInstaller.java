package br.com.contas.mobile.update;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import br.com.contas.mobile.net.ApiClient;
import java.io.*;
import java.util.Arrays;
import java.util.HashSet;

public final class UpdateInstaller {
    private UpdateInstaller() {}
    private static long version(PackageInfo p) {
        return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;
    }
    @SuppressWarnings("deprecation")
    public static void downloadAndVerify(Context context,ApiClient api,int expectedVersion) throws Exception {
        File target=UpdateProvider.file(context);
        File temporary=new File(context.getFilesDir(),"contas-update-download.apk");
        try {
            try(OutputStream file=new FileOutputStream(temporary);
                OutputStream limited=new FilterOutputStream(file) {
                    long size;
                    @Override public void write(int b) throws IOException {
                        if(++size>200L*1024*1024) throw new IOException("Atualização muito grande.");
                        out.write(b);
                    }
                    @Override public void write(byte[] b,int off,int len) throws IOException {
                        if((size+=len)>200L*1024*1024) throw new IOException("Atualização muito grande.");
                        out.write(b,off,len);
                    }
                }) {
                api.download("/app-update/apk",limited);
            }
            PackageManager pm=context.getPackageManager();
            int flags=PackageManager.GET_SIGNATURES;
            PackageInfo current=pm.getPackageInfo(context.getPackageName(),flags);
            PackageInfo next=pm.getPackageArchiveInfo(temporary.getAbsolutePath(),flags);
            if(next==null || !context.getPackageName().equals(next.packageName) ||
                    version(next)!=expectedVersion || version(next)<=version(current) ||
                    current.signatures==null || next.signatures==null ||
                    !new HashSet<Signature>(Arrays.asList(current.signatures)).equals(new HashSet<Signature>(Arrays.asList(next.signatures))))
                throw new IOException("APK incompatível com a instalação atual ou assinatura diferente.");
            if(target.exists() && !target.delete()) throw new IOException("Não foi possível substituir a atualização.");
            if(!temporary.renameTo(target)) throw new IOException("Não foi possível preparar a atualização.");
        } finally { if(temporary.exists()) temporary.delete(); }
    }
}
