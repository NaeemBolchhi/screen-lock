package moe.shizuku.api;

import android.os.IBinder;
import android.os.Parcel;
import android.os.Parcelable;

/** Shizuku sends its binder wrapped in a class with exactly this name. */
public class BinderContainer implements Parcelable {
    public final IBinder binder;

    BinderContainer(IBinder b) { binder = b; }

    public int describeContents() { return 0; }

    public void writeToParcel(Parcel p, int flags) { p.writeStrongBinder(binder); }

    public static final Creator<BinderContainer> CREATOR = new Creator<BinderContainer>() {
        public BinderContainer createFromParcel(Parcel p) { return new BinderContainer(p.readStrongBinder()); }
        public BinderContainer[] newArray(int n) { return new BinderContainer[n]; }
    };
}
