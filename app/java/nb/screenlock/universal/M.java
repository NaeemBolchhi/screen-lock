package nb.screenlock.universal;

import android.app.Activity;
import android.os.Bundle;

/** Invisible window behind the launcher icon, widget and unlocked tile. */
public class M extends Activity implements Runnable {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        L.start(this, false, this);
    }

    public void run() {
        finish();
    }
}
