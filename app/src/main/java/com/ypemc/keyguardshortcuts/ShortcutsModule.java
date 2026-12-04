package com.ypemc.keyguardshortcuts;

import android.content.Context;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Set;

public final class ShortcutsModule extends XposedModule {
  static final String TAG = "KeyguardShortcuts";
  private volatile RecorderShortcut shortcut;

  @Override
  public void onPackageReady(PackageReadyParam param) {
    if (!"com.android.systemui".equals(param.getPackageName()) || !param.isFirstPackage()) return;
    ClassLoader loader = param.getClassLoader();
    try {
      Class<?> repository =
          loader.loadClass(
              "com.android.systemui.keyguard.data.repository.KeyguardQuickAffordanceRepository");
      for (Constructor<?> ctor : repository.getDeclaredConstructors()) {
        Class<?>[] types = ctor.getParameterTypes();
        if (types.length != 9 || types[0] != Context.class || types[6] != Set.class) continue;
        hook(ctor)
            .intercept(
                chain -> {
                  Object[] args = chain.getArgs().toArray();
                  Registry registry = null;
                  try {
                    registry = new Registry((Context) args[0], args[4], loader, (Set<?>) args[6]);
                    args[6] = registry.configs;
                  } catch (Exception | LinkageError e) {
                    Log.e(TAG, "Could not prepare shortcuts", e);
                  }
                  Object result = chain.proceed(args);
                  if (registry != null) {
                    try {
                      registry.attach(chain.getThisObject());
                      shortcut = registry.recorder;
                    } catch (Exception | LinkageError e) {
                      Log.e(TAG, "Could not observe shortcuts", e);
                    }
                  }
                  return result;
                });
        break;
      }
      // Notification changes also cover pause, save, and foreground-service teardown.
      for (Method method :
          loader
              .loadClass("com.android.systemui.statusbar.NotificationListener")
              .getDeclaredMethods()) {
        if (!method.getName().equals("onNotificationPosted")
            && !method.getName().equals("onNotificationRemoved")) continue;
        if (method.getParameterCount() == 0
            || method.getParameterTypes()[0] != StatusBarNotification.class) continue;
        hook(method)
            .intercept(
                chain -> {
                  Object result = chain.proceed();
                  StatusBarNotification sbn = (StatusBarNotification) chain.getArg(0);
                  RecorderShortcut current = shortcut;
                  if (current != null
                      && sbn != null
                      && RecorderShortcut.PACKAGE.equals(sbn.getPackageName()))
                    current.refreshSoon();
                  return result;
                });
      }
    } catch (Exception | LinkageError e) {
      Log.e(TAG, "Unsupported SystemUI build", e);
    }
  }
}
