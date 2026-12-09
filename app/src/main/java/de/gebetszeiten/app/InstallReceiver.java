package de.gebetszeiten.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Empfaengt den Stand der Installation und oeffnet die Bestaetigung des Systems. */
public class InstallReceiver extends BroadcastReceiver {

    static final String ACTION = "de.gebetszeiten.app.INSTALL_STATUS";

    interface Listener {
        void onInstallFailed(String message);
    }

    static volatile Listener listener;

    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    context.startActivity(confirm);
                    return;
                } catch (RuntimeException e) {
                    fail(String.valueOf(e.getMessage()));
                    return;
                }
            }
            fail("no confirm intent");
        } else if (status != PackageInstaller.STATUS_SUCCESS) {
            fail(intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        }
    }

    private static void fail(String message) {
        Listener l = listener;
        if (l != null) {
            l.onInstallFailed(message == null ? "" : message);
        }
    }
}
