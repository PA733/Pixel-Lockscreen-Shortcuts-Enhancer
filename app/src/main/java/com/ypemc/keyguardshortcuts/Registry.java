package com.ypemc.keyguardshortcuts;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

final class Registry {
  private static final Uri PICKER =
      Uri.parse(
          "content://com.android.systemui.customization/lockscreen_quickaffordance/affordances");
  private static final Uri SELECTIONS =
      Uri.withAppendedPath(
          Uri.parse("content://com.android.systemui.customization/lockscreen_quickaffordance"),
          "selections");
  final CopyOnWriteArraySet<Object> configs;
  final RecorderShortcut recorder;
  private final HostModels models;
  private final Map<String, HostModels.Entry> entries = new HashMap<>();
  private final Handler main = new Handler(Looper.getMainLooper());
  private Map<String, Object> byId;
  private Context observedUser;
  private final ContentObserver observer =
      new ContentObserver(main) {
        @Override
        public void onChange(boolean self) {
          reload();
        }
      };

  Registry(Context system, Object users, ClassLoader loader, Set<?> original) throws Exception {
    models = new HostModels(system, users, loader);
    configs = new CopyOnWriteArraySet<>(original);
    List<Shortcut> builtins = Shortcut.builtins(models.strings);
    recorder = new RecorderShortcut(models, builtins.get(0));
    configs.add(recorder.entry.proxy);
    // Populate both collections before the repository creates its selection flow.
    update(models.user(), false);
  }

  @SuppressWarnings("unchecked")
  void attach(Object repository) throws Exception {
    Field field = repository.getClass().getField("configsByAffordanceId");
    field.setAccessible(true);
    byId = new ConcurrentHashMap<>((Map<String, Object>) field.get(repository));
    field.set(repository, byId);
    recorder.observe();
    BroadcastReceiver changed =
        new BroadcastReceiver() {
          @Override
          public void onReceive(Context c, Intent i) {
            main.post(Registry.this::reload);
          }
        };
    IntentFilter packages = new IntentFilter();
    packages.addAction(Intent.ACTION_PACKAGE_ADDED);
    packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
    packages.addAction(Intent.ACTION_PACKAGE_CHANGED);
    packages.addDataScheme("package");
    models.system.registerReceiver(changed, packages);
    IntentFilter users = new IntentFilter("android.intent.action.USER_SWITCHED");
    users.addAction(Intent.ACTION_USER_UNLOCKED);
    models.system.registerReceiver(changed, users);
    main.post(this::reload);
  }

  private void reload() {
    try {
      Context user = models.user();
      boolean sameUser = observedUser == user;
      if (!sameUser) {
        if (observedUser != null)
          observedUser.getContentResolver().unregisterContentObserver(observer);
        user.getContentResolver().registerContentObserver(Catalog.URI, false, observer);
        observedUser = user;
      }
      update(user, sameUser);
      user.getContentResolver().notifyChange(PICKER, null);
    } catch (Exception e) {
      Log.e(ShortcutsModule.TAG, "Could not refresh shortcuts", e);
    }
  }

  private void update(Context user, boolean sameUser) throws Exception {
    List<Shortcut> rows = new ArrayList<>(Shortcut.builtins(models.strings));
    try (Cursor cursor = user.getContentResolver().query(Catalog.URI, null, null, null, null)) {
      if (cursor == null) throw new IllegalStateException("Catalog unavailable");
      while (cursor.moveToNext()) rows.add(Shortcut.parse(cursor.getString(0)));
    } catch (RuntimeException e) {
      if (sameUser) throw e;
      // Before first unlock the module may be unavailable for this Android user.
      Log.w(ShortcutsModule.TAG, "Custom shortcuts unavailable", e);
    }
    Set<String> remaining = new HashSet<>(entries.keySet());
    for (Shortcut s : rows) {
      if (s.recorder()) continue;
      remaining.remove(s.id);
      HostModels.Entry entry = entries.get(s.id);
      if (entry == null) {
        entry = models.new Entry(s, null);
        entries.put(s.id, entry);
        configs.add(entry.proxy);
        if (byId != null) byId.put(s.id, entry.proxy);
      }
      entry.spec = s;
      entry.publish(
          Shortcut.accessible(user, s.target(false))
              && (!s.toggle() || Shortcut.accessible(user, s.target(true))),
          s.active);
    }
    if (sameUser && !remaining.isEmpty()) clearRemovedSelections(user, remaining);
    for (String id : remaining) {
      HostModels.Entry gone = entries.remove(id);
      gone.publish(false, false);
      configs.remove(gone.proxy);
      if (byId != null) byId.remove(id);
    }
  }

  private void clearRemovedSelections(Context user, Set<String> removed) {
    // Delete precisely (slot, shortcut). A concurrent selection of a different shortcut survives.
    Set<String> ids = Set.copyOf(removed);
    new Thread(
            () -> {
              try {
                Uri slots = PICKER.buildUpon().path("/lockscreen_quickaffordance/slots").build();
                try (Cursor cursor =
                    user.getContentResolver().query(slots, null, null, null, null)) {
                  if (cursor == null) return;
                  int column = cursor.getColumnIndexOrThrow("id");
                  while (cursor.moveToNext())
                    for (String id : ids)
                      user.getContentResolver()
                          .delete(SELECTIONS, null, new String[] {cursor.getString(column), id});
                }
              } catch (RuntimeException e) {
                Log.w(ShortcutsModule.TAG, "Could not clear removed shortcut", e);
              }
            },
            "Remove shortcut from lock screen")
        .start();
  }
}
