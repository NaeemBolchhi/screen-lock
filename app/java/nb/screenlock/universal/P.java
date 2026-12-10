package nb.screenlock.universal;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;
import moe.shizuku.api.BinderContainer;

/** Receives the binder that Shizuku pushes when this process starts. */
public class P extends ContentProvider {
    private static IBinder binder;

    static synchronized void set(IBinder b) {
        binder = b;
        P.class.notifyAll();
    }

    /** Returns a live binder, waiting up to the given time for one to arrive. */
    static synchronized IBinder get(long ms) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (binder == null || !binder.pingBinder()) {
            long left = end - System.currentTimeMillis();
            if (left <= 0) return null;
            P.class.wait(left);
        }
        return binder;
    }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        if ("sendBinder".equals(method) && extras != null) {
            extras.setClassLoader(BinderContainer.class.getClassLoader());
            BinderContainer c = extras.getParcelable("moe.shizuku.privileged.api.intent.extra.BINDER");
            if (c != null && c.binder != null) set(c.binder);
        }
        return new Bundle();
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
