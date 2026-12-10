package qemo.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * QQ 模块启动时发 qemo.QUERY 来问当前开关值，这里原样广播回去。
 * 这样即使 QQ 是在开关拨动之后才启动的，也能拿到最新值，且不需要任何权限。
 */
public class QueryReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        boolean v = SettingsProvider.isShowPlaceholder(context);
        Intent r = new Intent("qemo.SETTING");
        r.putExtra("v", v);
        r.setPackage("com.tencent.mobileqq");
        context.sendBroadcast(r);
    }
}
