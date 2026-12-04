package com.ypemc.keyguardshortcuts;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.os.UserManager;
import android.util.Log;
import android.widget.Toast;
import java.util.List;

final class RecorderShortcut {
  static final String PACKAGE = "com.google.android.apps.recorder";
  private static final ComponentName SERVICE =
      ComponentName.createRelative(PACKAGE, ".record.service.RecordingServiceImpl");
  private static final ComponentName START =
      ComponentName.createRelative(PACKAGE, ".record.ui.RecordActivity");
  private static final ComponentName SAVE =
      ComponentName.createRelative(PACKAGE, ".record.ui.RecordRelayActivity");
  final HostModels.Entry entry;
  private final HostModels host;
  private final Context system, strings;
  private Handler worker;
  private final Runnable refresh = this::refreshSafely;
  private final Runnable settle = this::refreshSafely;
  // Accessed only on the worker. A second press during a transition cannot invert a stale state.
  private Boolean expected;
  private int commandUid;
  private long deadline;

  RecorderShortcut(HostModels host, Shortcut spec) throws Exception {
    this.host = host;
    system = host.system;
    strings = host.strings;
    entry = host.new Entry(spec, () -> worker.post(this::toggle));
  }

  private static boolean installed(Context context) {
    try {
      PackageManager pm = context.getPackageManager();
      return pm.getActivityInfo(START, 0).enabled
          && pm.getActivityInfo(SAVE, 0).enabled
          && pm.getApplicationInfo(PACKAGE, 0).enabled;
    } catch (PackageManager.NameNotFoundException e) {
      return false;
    }
  }

  void observe() {
    HandlerThread thread = new HandlerThread("Recorder shortcut");
    thread.start();
    worker = new Handler(thread.getLooper());
    system
        .getSystemService(AudioManager.class)
        .registerAudioRecordingCallback(
            new AudioManager.AudioRecordingCallback() {
              @Override
              public void onRecordingConfigChanged(List<AudioRecordingConfiguration> configs) {
                refreshSoon();
              }
            },
            worker);
    BroadcastReceiver receiver =
        new BroadcastReceiver() {
          @Override
          public void onReceive(Context context, Intent intent) {
            refreshSoon();
          }
        };
    IntentFilter events = new IntentFilter(Intent.ACTION_SCREEN_ON);
    events.addAction(Intent.ACTION_USER_UNLOCKED);
    events.addAction("android.intent.action.USER_SWITCHED");
    system.registerReceiver(receiver, events, null, worker);
    IntentFilter packages = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
    packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
    packages.addAction(Intent.ACTION_PACKAGE_CHANGED);
    packages.addDataScheme("package");
    packages.addDataSchemeSpecificPart(PACKAGE, android.os.PatternMatcher.PATTERN_LITERAL);
    system.registerReceiver(receiver, packages, null, worker);
    refreshSoon();
  }

  void refreshSoon() {
    worker.removeCallbacks(refresh);
    worker.post(refresh);
    // The audio callback can precede the service entering or leaving the foreground.
    worker.removeCallbacks(settle);
    worker.postDelayed(settle, 650);
  }

  @SuppressWarnings("deprecation")
  private boolean recording(int recorderUid) {
    for (ActivityManager.RunningServiceInfo info :
        system.getSystemService(ActivityManager.class).getRunningServices(Integer.MAX_VALUE)) {
      if (info.foreground && SERVICE.equals(info.service) && info.uid == recorderUid) return true;
    }
    return false;
  }

  private boolean refreshState(Context context) throws Exception {
    boolean available =
        context.getSystemService(UserManager.class).isUserUnlocked() && installed(context);
    int uid = available ? context.getPackageManager().getApplicationInfo(PACKAGE, 0).uid : -1;
    if (expected != null && uid != commandUid) expected = null;
    boolean running = available && recording(uid);
    entry.publish(available, running);
    if (expected != null) {
      if (expected == running || !available) expected = null;
      else if (SystemClock.uptimeMillis() >= deadline) {
        failure(expected);
        expected = null;
      } else {
        worker.removeCallbacks(refresh);
        worker.postDelayed(refresh, 160);
      }
    }
    return running;
  }

  private void refreshSafely() {
    try {
      refreshState(host.user());
    } catch (Exception e) {
      Log.e(ShortcutsModule.TAG, "Cannot read Recorder state", e);
    }
  }

  private void toggle() {
    boolean start = true;
    try {
      Context context = host.user();
      UserManager manager = context.getSystemService(UserManager.class);
      if (!manager.isUserUnlocked() || !installed(context)) return;
      start = !refreshState(context);
      if (expected != null) return;
      Intent intent =
          new Intent()
              .setComponent(start ? START : SAVE)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
      if (start) intent.putExtra("extra_start_record_at_once", true);
      else intent.setAction(PACKAGE + ".RECORDING_SAVE");
      context.startActivity(intent);
      expected = start;
      commandUid = context.getPackageManager().getApplicationInfo(PACKAGE, 0).uid;
      deadline = SystemClock.uptimeMillis() + 6000;
      refreshSoon();
    } catch (Exception e) {
      Log.e(ShortcutsModule.TAG, "Recorder command failed", e);
      failure(start);
    }
  }

  private void failure(boolean start) {
    new Handler(Looper.getMainLooper())
        .post(
            () ->
                Toast.makeText(
                        system,
                        strings.getString(start ? R.string.failed_start : R.string.failed_stop),
                        Toast.LENGTH_SHORT)
                    .show());
  }
}
