package com.ypemc.keyguardshortcuts;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import java.util.List;
import java.util.UUID;
import org.json.JSONException;
import org.json.JSONObject;

final class Shortcut {
  static final String APP = "com.ypemc.keyguardshortcuts";
  static final String REC = "pixel_recorder";
  static final String WECHAT = "com.tencent.mm", ALIPAY = "com.eg.android.AlipayGphone";
  final String id, title, icon, start, stop;
  final boolean unlock, active;

  Shortcut(
      String id,
      String title,
      String icon,
      boolean unlock,
      String start,
      String stop,
      boolean active) {
    this.id = id;
    this.title = title;
    this.icon = icon;
    this.unlock = unlock;
    this.start = start;
    this.stop = stop;
    this.active = active;
  }

  static String newId() {
    return "custom_" + UUID.randomUUID();
  }

  boolean custom() {
    return id.startsWith("custom_");
  }

  boolean toggle() {
    return !stop.isEmpty();
  }

  boolean recorder() {
    return REC.equals(id);
  }

  Shortcut withActive(boolean value) {
    return new Shortcut(id, title, icon, unlock, start, stop, value);
  }

  static List<Shortcut> builtins(Context c) {
    return List.of(
        new Shortcut(
            REC, c.getString(R.string.shortcut), "ic_mic_expressive", false, "", "save", false),
        wechat(c, "wx_me", R.string.wx_me, "ic_account_circle", "launch_type_my_qrcode"),
        wechat(c, "wx_scan", R.string.wx_scan, "ic_qr_code_scanner", "launch_type_scan_qrcode"),
        wechat(c, "wx_pay", R.string.wx_pay, "ic_wallet_lockscreen", "launch_type_offline_wallet"),
        alipay(
            c,
            "ali_scan",
            R.string.ali_scan,
            "ic_qr_code_scanner",
            "10000007&sourceId=scan3dtouch"),
        alipay(c, "ali_pay", R.string.ali_pay, "ic_wallet_lockscreen", "20000056"),
        alipay(c, "ali_transit", R.string.ali_transit, "ic_location", "200011235&source=3dtouch"));
  }

  private static Shortcut wechat(Context c, String id, int label, String icon, String type) {
    return new Shortcut(id, c.getString(label), icon, true, type, "", false);
  }

  private static Shortcut alipay(Context c, String id, int label, String icon, String appId) {
    return new Shortcut(
        id,
        c.getString(label),
        icon,
        true,
        "alipays://platformapi/startapp?appId=" + appId,
        "",
        false);
  }

  Intent target(boolean stopping) {
    if (recorder()) throw new IllegalStateException("Recorder is handled by SystemUI");
    if (custom()) {
      ComponentName name = ComponentName.unflattenFromString(stopping ? stop : start);
      if (name == null) throw new IllegalArgumentException("Invalid component");
      return new Intent().setComponent(name);
    }
    if (id.startsWith("wx_"))
      return new Intent("com.tencent.mm.ui.ShortCutDispatchAction")
          .setClassName(WECHAT, WECHAT + ".ui.ShortCutDispatchActivity")
          .putExtra("LauncherUI.Shortcut.LaunchType", start);
    return new Intent(Intent.ACTION_VIEW, Uri.parse(start)).setPackage(ALIPAY);
  }

  boolean available(Context c) {
    if (recorder()) return RecorderShortcut.installed(c);
    try {
      return accessible(c, target(false)) && (!toggle() || accessible(c, target(true)));
    } catch (RuntimeException e) {
      return false;
    }
  }

  static boolean accessible(Context c, Intent intent) {
    PackageManager pm = c.getPackageManager();
    try {
      ComponentName name =
          intent.getComponent() != null ? intent.getComponent() : intent.resolveActivity(pm);
      if (name == null || APP.equals(name.getPackageName())) return false;
      ActivityInfo info = pm.getActivityInfo(name, 0);
      return info.exported
          && info.enabled
          && info.applicationInfo.enabled
          && (info.permission == null
              || pm.checkPermission(info.permission, APP) == PackageManager.PERMISSION_GRANTED);
    } catch (PackageManager.NameNotFoundException | RuntimeException e) {
      return false;
    }
  }

  JSONObject json() throws JSONException {
    return new JSONObject()
        .put("id", id)
        .put("title", title)
        .put("icon", icon)
        .put("unlock", unlock)
        .put("start", start)
        .put("stop", stop)
        .put("active", active);
  }

  static Shortcut parse(String value) throws JSONException {
    JSONObject j = new JSONObject(value);
    return new Shortcut(
        j.getString("id"),
        j.getString("title"),
        j.getString("icon"),
        j.getBoolean("unlock"),
        j.getString("start"),
        j.getString("stop"),
        j.optBoolean("active"));
  }
}
