package lt.justas.paprastas;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;

/**
 * Runs right after Paprastas was updated. While the update installed, Android showed the
 * phone's other home screen; bring Paprastas back on top (only if it is the default home).
 * Needs "Display over other apps" on Android 10+ to be allowed to open from the background.
 */
public class UpdatedReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) return;
        try {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = c.getPackageManager().resolveActivity(home, 0);
            if (ri == null || ri.activityInfo == null || !c.getPackageName().equals(ri.activityInfo.packageName)) return;
            Intent open = new Intent(c, HomeActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(open);
        } catch (Exception ignored) {
        }
    }

    static boolean canReopen(Context c) {
        try {
            return android.provider.Settings.canDrawOverlays(c);
        } catch (Throwable t) {
            return false;
        }
    }
}
