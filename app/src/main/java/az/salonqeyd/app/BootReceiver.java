package az.salonqeyd.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Cihaz açılanda (ayar aktivdirsə) qeydi avtomatik başladır. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action);
        if (!boot || !new Prefs(context).autoStart()) {
            return;
        }
        try {
            Intent svc = new Intent(context, RecorderService.class).setAction(RecorderService.ACTION_START);
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(svc);
            } else {
                context.startService(svc);
            }
        } catch (Exception e) {
            // Sistem arxa plandan xidmət başlatmağa icazə vermirsə, proqramı özünü açsın.
            try {
                Intent open = new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(MainActivity.EXTRA_AUTOSTART, true);
                context.startActivity(open);
            } catch (Exception ignored) {
            }
        }
    }
}
