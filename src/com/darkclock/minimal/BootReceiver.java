package com.darkclock.minimal;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机自动拉起时钟（部分新系统会限制后台启动，可在系统设置里允许自启动）。 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Prefs.getBool(context, Prefs.BOOT, false)) return;
        try {
            Intent it = new Intent(context, MainActivity.class);
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            context.startActivity(it);
        } catch (Exception ignored) {
        }
    }
}
