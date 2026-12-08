package com.custom.miboxlauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Ensures CODEX OS background remote/HLS services wake immediately after TV power-on / reboot,
 * and falls back to launching CODEX OS Home if not yet initialized.
 */
public class CodexBootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String act = intent.getAction();
        if (act == null) return;

        // Always start CODEX Remote & local HLS helper foreground service on boot / package update
        try {
            Intent svc = new Intent(context, CodexRemoteService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(svc);
            } else {
                context.startService(svc);
            }
        } catch (Throwable ignored) {}

        // If Android finishes boot and MainActivity has not started yet in this process, bring CODEX OS Home up
        if ((Intent.ACTION_BOOT_COMPLETED.equals(act)
                || "android.intent.action.QUICKBOOT_POWERON".equals(act))
                && !MainActivity.hasStartedInProcess()) {
            try {
                Intent home = new Intent(context, MainActivity.class);
                home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                context.startActivity(home);
            } catch (Throwable ignored) {}
        }
    }
}
