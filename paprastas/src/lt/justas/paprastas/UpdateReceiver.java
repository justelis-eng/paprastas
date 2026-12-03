package lt.justas.paprastas;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Result of a self-update install session. */
public class UpdateReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
        String name = i.getStringExtra("versionName");
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            if (i.getBooleanExtra("manual", false)) {
                // Started from the helper screen: show Android's confirm screen to the helper
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        c.startActivity(confirm);
                    } catch (Exception ignored) {
                    }
                }
                Updater.setStatus(c, "Waiting for confirmation to install " + name + ".");
            } else {
                // Never show install screens to her: leave it for the helper
                Updater.setStatus(c, "Version " + name + " needs a confirmation: open the helper screen → Check for updates now.");
            }
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            Updater.setStatus(c, "Updated to " + name + ".");
        } else {
            String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Updater.setStatus(c, "Install of " + name + " failed (" + status + ")" + (msg != null ? ": " + msg : "") + ".");
        }
    }
}
