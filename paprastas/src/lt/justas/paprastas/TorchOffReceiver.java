package lt.justas.paprastas;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.hardware.camera2.CameraManager;

/** Fired by the flashlight auto-off alarm. */
public class TorchOffReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        try {
            CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            String id = Ui.findFlash(cm);
            if (id != null) cm.setTorchMode(id, false);
        } catch (Exception ignored) {
        }
    }
}
