package nb.screenlock.universal;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.provider.Settings;
import android.widget.Toast;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The lock logic. */
class L extends Thread {
    static final String[] CMD = {"input", "keyevent", "223"};
    private static final String SERVICE = "moe.shizuku.server.IShizukuService";

    private static boolean busy;
    private static IBinder attached;

    // static: Shizuku keeps the first callback binder for as long as this process lives
    private static volatile CountDownLatch answer;
    private static volatile boolean allowed;
    private volatile CountDownLatch connected;
    private volatile IBinder userService;

    /** Shizuku's callbacks to this app (IShizukuApplication). */
    private static final Binder app = new Binder() {
        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == 2) return true; // bindApplication: nothing needed
            if (code != 3) return super.onTransact(code, data, reply, flags);
            data.enforceInterface("moe.shizuku.server.IShizukuApplication");
            data.readInt(); // request code
            if (data.readInt() != 0) {
                Bundle b = Bundle.CREATOR.createFromParcel(data);
                allowed = b.getBoolean("shizuku:request-permission-reply-allowed");
            }
            if (answer != null) answer.countDown();
            return true;
        }
    };

    /** IShizukuServiceConnection for the fallback path. */
    private final Binder connection = new Binder() {
        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code != 1 && code != 2) return super.onTransact(code, data, reply, flags);
            data.enforceInterface("moe.shizuku.server.IShizukuServiceConnection");
            if (code == 1) userService = data.readStrongBinder();
            if (connected != null) connected.countDown();
            return true;
        }
    };

    private final Context context;
    private final boolean locked; // already on the lock screen: show nothing that needs unlocking
    private final Runnable done;

    private L(Context context, boolean locked, Runnable done) {
        this.context = context.getApplicationContext();
        this.locked = locked;
        this.done = done;
    }

    /** Runs in the background; done (may be null) is called on the main thread. */
    static synchronized void start(Context context, boolean locked, Runnable done) {
        if (busy) {
            if (done != null) done.run();
            return;
        }
        busy = true;
        new L(context, locked, done).start();
    }

    @Override public void run() {
        String error;
        try {
            error = lock();
        } catch (Exception e) {
            error = "Couldn't lock the screen: " + e.getMessage();
        }
        final String message = error;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            public void run() {
                if (message != null) Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                if (done != null) done.run();
                synchronized (L.class) {
                    busy = false;
                }
            }
        });
    }

    /** Returns null on success, otherwise a message for the user. */
    private String lock() throws Exception {
        if (root()) return null;
        try {
            if (shizuku()) return null;
        } catch (Exception e) {
            // Shizuku failed: fall through to accessibility
        }
        return accessibility();
    }

    private static boolean root() {
        try {
            final Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "input keyevent 223"});
            final int[] exit = {-1};
            Thread waiter = new Thread() {
                public void run() {
                    try {
                        exit[0] = p.waitFor();
                    } catch (InterruptedException e) {
                        // leave exit as failed
                    }
                }
            };
            waiter.start();
            waiter.join(15000); // time to answer a root prompt
            if (waiter.isAlive()) {
                p.destroy();
                return false;
            }
            return exit[0] == 0;
        } catch (Exception e) {
            return false; // no su
        }
    }

    private boolean shizuku() throws Exception {
        IBinder server = P.get(0);
        if (server == null) server = sui();
        if (server == null) server = P.get(1500);
        if (server == null) return false;

        if (server != attached) {
            attach(server);
            attached = server;
        }

        SharedPreferences prefs = context.getSharedPreferences("p", Context.MODE_PRIVATE);
        if (readBoolean(call(server, 16, null))) { // checkSelfPermission
            prefs.edit().remove("denied").apply();
        } else {
            // Shizuku's "Deny" only covers one request, so remember it here
            if (locked || prefs.getBoolean("denied", false)) return false;
            answer = new CountDownLatch(1);
            Parcel data = request(SERVICE);
            data.writeInt(1);
            call(server, 15, data).recycle(); // requestPermission
            if (!answer.await(30, TimeUnit.SECONDS)) return false;
            if (!allowed) {
                prefs.edit().putBoolean("denied", true).commit();
                return false;
            }
        }

        try {
            if (newProcess(server)) return true;
        } catch (Exception e) {
            // removed or blocked in this Shizuku build: use the user service
        }
        return userService(server);
    }

    private String accessibility() throws InterruptedException {
        if (Build.VERSION.SDK_INT < 28) return "Needs root or Shizuku on this Android version";

        String enabled = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName me = new ComponentName(context, A.class);
        boolean on = false;
        if (enabled != null) {
            for (String name : enabled.split(":")) {
                if (me.equals(ComponentName.unflattenFromString(name))) on = true;
            }
        }
        // the service can take a moment to connect after a cold start
        for (int i = 0; on && A.instance == null && i < 30; i++) Thread.sleep(100);

        A service = A.instance;
        if (service != null && service.performGlobalAction(8)) return null; // GLOBAL_ACTION_LOCK_SCREEN

        if (locked) return "Unlock and tap again to finish setup";
        context.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        return on ? "Turn the Screen Lock service off and on again" : "Turn on Screen Lock, then tap the icon again";
    }

    private static boolean newProcess(IBinder server) throws Exception {
        Parcel data = request(SERVICE);
        data.writeStringArray(CMD);
        data.writeStringArray(null);
        data.writeString(null);
        Parcel reply = call(server, 8, data);
        IBinder process = reply.readStrongBinder();
        reply.recycle();
        if (process == null) return false;
        Parcel result = call(process, 4, request("moe.shizuku.server.IRemoteProcess")); // waitFor
        int exit = result.readInt();
        result.recycle();
        return exit == 0;
    }

    private boolean userService(IBinder server) throws Exception {
        Bundle args = new Bundle();
        args.putParcelable("shizuku:user-service-arg-component", new ComponentName(context.getPackageName(), S.class.getName()));
        args.putInt("shizuku:user-service-arg-version-code", 1);
        args.putBoolean("shizuku:user-service-arg-daemon", false);
        args.putString("shizuku:user-service-arg-process-name", "s");
        args.putString("shizuku:user-service-arg-tag", "s");

        userService = null;
        connected = new CountDownLatch(1);
        serviceCall(server, 12, args); // addUserService
        if (!connected.await(15, TimeUnit.SECONDS) || userService == null) return false;

        Parcel reply = Parcel.obtain();
        Parcel data = Parcel.obtain();
        userService.transact(IBinder.FIRST_CALL_TRANSACTION, data, reply, 0);
        reply.readException();
        int exit = reply.readInt();
        data.recycle();
        reply.recycle();

        args.putBoolean("shizuku:user-service-remove", true);
        serviceCall(server, 13, args); // removeUserService
        return exit == 0;
    }

    private void serviceCall(IBinder server, int code, Bundle args) throws Exception {
        Parcel data = request(SERVICE);
        data.writeStrongBinder(connection);
        data.writeInt(1);
        args.writeToParcel(data, 0);
        call(server, code, data).recycle();
    }

    private void attach(IBinder server) throws Exception {
        Bundle args = new Bundle();
        args.putInt("shizuku:attach-api-version", 13);
        args.putString("shizuku:attach-package-name", context.getPackageName());
        Parcel data = request(SERVICE);
        data.writeStrongBinder(app);
        data.writeInt(1);
        args.writeToParcel(data, 0);
        try {
            call(server, 18, data).recycle();
        } catch (UnsupportedOperationException e) { // servers older than API 13
            data = request(SERVICE);
            data.writeStrongBinder(app);
            data.writeString(context.getPackageName());
            call(server, 14, data).recycle();
        }
    }

    private static Parcel request(String descriptor) {
        Parcel data = Parcel.obtain();
        data.writeInterfaceToken(descriptor);
        return data;
    }

    private static Parcel call(IBinder target, int code, Parcel data) throws RemoteException {
        if (data == null) data = request(SERVICE);
        Parcel reply = Parcel.obtain();
        try {
            if (!target.transact(code, data, reply, 0)) throw new UnsupportedOperationException("call " + code);
            reply.readException();
            return reply;
        } finally {
            data.recycle();
        }
    }

    private static boolean readBoolean(Parcel reply) {
        boolean value = reply.readInt() != 0;
        reply.recycle();
        return value;
    }

    /** Sui (the Magisk module) hands out its binder through the activity service instead. */
    private static IBinder sui() {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            IBinder am = (IBinder) Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class).invoke(null, "activity");
            data.writeInterfaceToken("android.app.IActivityManager");
            data.writeInt(2);
            if (!am.transact(('_' << 24) | ('S' << 16) | ('U' << 8) | 'I', data, reply, 0)) return null;
            reply.readException();
            IBinder b = reply.readStrongBinder();
            if (b != null) P.set(b);
            return b;
        } catch (Exception e) {
            return null;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }
}
