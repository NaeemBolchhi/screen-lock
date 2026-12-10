package nb.screenlock.universal;

import android.os.Binder;
import android.os.Parcel;
import android.os.RemoteException;

/** Fallback: Shizuku runs this class in its own shell or root process. */
public class S extends Binder {
    static final int DESTROY = 16777115;

    static int sleep() {
        try {
            return Runtime.getRuntime().exec(L.CMD).waitFor();
        } catch (Exception e) {
            return -1;
        }
    }

    @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
        if (code == DESTROY) System.exit(0);
        if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags);
        int result = sleep();
        reply.writeNoException();
        reply.writeInt(result);
        return true;
    }
}
