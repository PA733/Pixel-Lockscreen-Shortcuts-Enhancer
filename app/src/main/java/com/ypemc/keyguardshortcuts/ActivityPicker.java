package com.ypemc.keyguardshortcuts;

import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.pm.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

final class ActivityPicker {
  private final Screen screen;
  private final Consumer<String> select;

  private record Target(String app, String component) {}

  private List<Target> all = List.of(), matches = List.of();

  ActivityPicker(Screen screen, Consumer<String> select) {
    this.screen = screen;
    this.select = select;
  }

  void show() {
    LinearLayout content = screen.column();
    content.setPadding(screen.dp(16), 0, screen.dp(16), 0);
    EditText search = new EditText(screen);
    search.setSingleLine(true);
    search.setHint(R.string.search_activity);
    content.addView(search);
    TextView status = screen.text(screen.getString(R.string.loading), 14, screen.muted);
    content.addView(status);
    ListView list = new ListView(screen);
    content.addView(list, -1, screen.dp(320));
    BaseAdapter adapter =
        new BaseAdapter() {
          public int getCount() {
            return matches.size();
          }

          public Target getItem(int pos) {
            return matches.get(pos);
          }

          public long getItemId(int pos) {
            return pos;
          }

          public View getView(int pos, View old, ViewGroup parent) {
            LinearLayout r = (LinearLayout) old;
            if (r == null) {
              r = screen.column();
              r.setPadding(0, screen.dp(8), 0, screen.dp(8));
              r.addView(screen.text("", 16, screen.fg));
              r.addView(screen.text("", 13, screen.muted));
            }
            Target target = getItem(pos);
            ((TextView) r.getChildAt(0)).setText(target.app);
            ((TextView) r.getChildAt(1)).setText(target.component);
            return r;
          }
        };
    list.setAdapter(adapter);
    AlertDialog dialog =
        new AlertDialog.Builder(screen)
            .setTitle(R.string.choose_activity)
            .setView(content)
            .setNegativeButton(R.string.cancel, null)
            .show();
    Runnable filter =
        () -> {
          String term = search.getText().toString().trim().toLowerCase(Locale.ROOT);
          List<Target> found = new ArrayList<>();
          for (Target t : all)
            if ((t.app + " " + t.component).toLowerCase(Locale.ROOT).contains(term)) found.add(t);
          matches = found;
          adapter.notifyDataSetChanged();
          status.setText(R.string.no_match);
          status.setVisibility(matches.isEmpty() ? View.VISIBLE : View.GONE);
        };
    list.setOnItemClickListener(
        (p, v, pos, id) -> {
          select.accept(matches.get(pos).component);
          dialog.dismiss();
        });
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int c, int n) {}

          public void afterTextChanged(Editable e) {
            filter.run();
          }

          public void onTextChanged(CharSequence s, int a, int b, int c) {}
        });
    new Thread(
            () -> {
              List<Target> targets = new ArrayList<>();
              PackageManager pm = screen.getPackageManager();
              for (PackageInfo pkg : pm.getInstalledPackages(PackageManager.GET_ACTIVITIES)) {
                if (pkg.activities == null
                    || pkg.packageName.equals(Shortcut.APP)
                    || !pkg.applicationInfo.enabled) continue;
                String label = pkg.applicationInfo.loadLabel(pm).toString();
                for (ActivityInfo a : pkg.activities) {
                  if (!a.enabled
                      || !a.exported
                      || (a.permission != null
                          && pm.checkPermission(a.permission, Shortcut.APP)
                              != PackageManager.PERMISSION_GRANTED)) continue;
                  targets.add(
                      new Target(
                          label,
                          new ComponentName(pkg.packageName, a.name).flattenToShortString()));
                }
              }
              targets.sort(
                  Comparator.comparing(Target::app, String.CASE_INSENSITIVE_ORDER)
                      .thenComparing(Target::component));
              screen.runOnUiThread(
                  () -> {
                    if (!dialog.isShowing() || screen.isDestroyed()) return;
                    all = targets;
                    filter.run();
                  });
            },
            "Activity picker")
        .start();
  }
}
