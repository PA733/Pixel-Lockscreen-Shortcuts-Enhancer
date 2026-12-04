package com.ypemc.keyguardshortcuts;

import android.content.Context;
import android.content.Intent;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** SystemUI owns these Kotlin models and flows, so construct them with its class loader. */
final class HostModels {
  private static final String CONFIG =
      "com.android.systemui.keyguard.data.quickaffordance.KeyguardQuickAffordanceConfig";
  private static final String MODELS = "com.android.systemui.common.shared.model.";
  private static final String ACTIVATION =
      "com.android.systemui.keyguard.shared.quickaffordance.ActivationState";
  final Context system, strings;
  private final Object users;
  private final Method getUserContext, newFlow, setValue;
  final Class<?> iface;
  private final Constructor<?> desc, icon, visible, toggleVisible, picker, launch;
  private final Object active, inactive, hidden, unavailable, handled;

  HostModels(Context system, Object users, ClassLoader loader) throws Exception {
    this.system = system;
    this.users = users;
    strings = system.createPackageContext(Shortcut.APP, 0);
    getUserContext = users.getClass().getMethod("getUserContext$1");
    iface = loader.loadClass(CONFIG);
    hidden = singleton(loader, CONFIG + "$LockScreenState$Hidden");
    unavailable = singleton(loader, CONFIG + "$PickerScreenState$UnavailableOnDevice");
    active = singleton(loader, ACTIVATION + "$Active");
    inactive = singleton(loader, ACTIVATION + "$Inactive");
    handled =
        loader
            .loadClass(CONFIG + "$OnTriggeredResult$Handled")
            .getConstructor(boolean.class)
            .newInstance(false);
    picker =
        loader
            .loadClass(CONFIG + "$PickerScreenState$Default")
            .getConstructor(Intent.class, int.class);
    launch =
        loader
            .loadClass(CONFIG + "$OnTriggeredResult$StartActivity")
            .getConstructor(Intent.class, boolean.class);
    desc = loader.loadClass(MODELS + "ContentDescription$Loaded").getConstructor(String.class);
    icon =
        loader
            .loadClass(MODELS + "Icon$Resource")
            .getConstructor(int.class, loader.loadClass(MODELS + "ContentDescription"));
    Class<?> visibleType = loader.loadClass(CONFIG + "$LockScreenState$Visible"),
        iconType = loader.loadClass(MODELS + "Icon");
    visible = visibleType.getConstructor(iconType);
    toggleVisible = visibleType.getConstructor(iconType, loader.loadClass(ACTIVATION));
    newFlow =
        loader
            .loadClass("kotlinx.coroutines.flow.StateFlowKt")
            .getMethod("MutableStateFlow", Object.class);
    setValue =
        loader
            .loadClass("kotlinx.coroutines.flow.StateFlowImpl")
            .getMethod("setValue", Object.class);
  }

  private static Object singleton(ClassLoader l, String name) throws Exception {
    return l.loadClass(name).getField("INSTANCE").get(null);
  }

  Context user() throws ReflectiveOperationException {
    return (Context) getUserContext.invoke(users);
  }

  final class Entry {
    volatile Shortcut spec;
    volatile boolean available;
    final Object flow, proxy;
    private final Object pickerState;

    Entry(Shortcut s, Runnable recordToggle) throws Exception {
      spec = s;
      flow = newFlow.invoke(null, hidden);
      Intent edit =
          new Intent()
              .setClassName(Shortcut.APP, Shortcut.APP + ".EditorActivity")
              .putExtra("id", s.id);
      pickerState = picker.newInstance(edit, 0);
      proxy =
          Proxy.newProxyInstance(
              iface.getClassLoader(),
              new Class<?>[] {iface},
              (p, m, args) -> {
                Shortcut current = spec;
                switch (m.getName()) {
                  case "getKey":
                  case "toString":
                    return current.id;
                  case "pickerName":
                    return current.title;
                  case "getPickerIconResourceId":
                    return iconId(current);
                  case "getPickerScreenState":
                    return available ? pickerState : unavailable;
                  case "getLockScreenState":
                    return flow;
                  case "onTriggered":
                    if (!available) return handled;
                    if (recordToggle != null) {
                      recordToggle.run();
                      return handled;
                    }
                    Intent intent =
                        new Intent()
                            .setClassName(Shortcut.APP, Shortcut.APP + ".LaunchActivity")
                            .putExtra("id", current.id);
                    return launch.newInstance(intent, !current.unlock);
                  case "equals":
                    return p == args[0];
                  case "hashCode":
                    return System.identityHashCode(p);
                  default:
                    throw new UnsupportedOperationException(m.toString());
                }
              });
    }

    void publish(boolean enabled, boolean on) throws ReflectiveOperationException {
      Shortcut s = spec;
      available = enabled;
      Object value = hidden;
      if (enabled) {
        String label = s.title;
        if (s.recorder()) label = strings.getString(on ? R.string.stop : R.string.start);
        else if (s.toggle())
          label = strings.getString(on ? R.string.turn_off : R.string.turn_on, s.title);
        Object image = icon.newInstance(iconId(s), desc.newInstance(label));
        value =
            s.toggle()
                ? toggleVisible.newInstance(image, on ? active : inactive)
                : visible.newInstance(image);
      }
      setValue.invoke(flow, value);
    }
  }

  private int iconId(Shortcut s) {
    int id = system.getResources().getIdentifier(s.icon, "drawable", "com.android.systemui");
    return id != 0 ? id : android.R.drawable.ic_menu_view;
  }
}
