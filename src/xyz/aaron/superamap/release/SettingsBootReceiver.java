package xyz.aaron.superamap.release;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Re-applies the saved USB ADB, network ADB and hotspot state after boot. */
public final class SettingsBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        SystemSettings.applyOnBoot(context, goAsync());
    }
}
