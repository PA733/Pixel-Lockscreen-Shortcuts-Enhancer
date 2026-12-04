package com.ypemc.keyguardshortcuts;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

/** Dispatch only stored configurations, under the module app's own UID. */
public final class LaunchActivity extends Activity {
  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    try {
      if (state != null) return;
      Shortcut s = Catalog.find(this, getIntent().getStringExtra("id"));
      if (s == null || s.recorder()) return;
      if (s.unlock && getSystemService(KeyguardManager.class).isDeviceLocked()) return;
      Intent target = s.target(s.active);
      if (!Shortcut.accessible(this, target))
        throw new IllegalStateException("Unavailable activity");
      startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      if (s.toggle()) Catalog.save(this, s.withActive(!s.active));
    } catch (RuntimeException e) {
      Log.w("KeyguardShortcuts", "Could not open shortcut", e);
      Toast.makeText(this, R.string.failed_launch, Toast.LENGTH_SHORT).show();
    } finally {
      finish();
    }
  }
}
