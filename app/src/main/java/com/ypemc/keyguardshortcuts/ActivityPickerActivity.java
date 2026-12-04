package com.ypemc.keyguardshortcuts;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Full-screen Material 3 Activity Picker:
 * - Groups exported activities by application with async cached app icons
 * - Prioritizes MAIN/LAUNCHER entry points with a badge
 * - Supports instant multi-keyword search and direct component strings
 */
public final class ActivityPickerActivity extends Screen {
  private record ActivityEntry(
      String packageName,
      String appLabel,
      String component,
      String shortName,
      boolean launcher,
      String searchable) {}

  private record AppGroup(
      String packageName, String appLabel, List<ActivityEntry> entries) {}

  private sealed interface RowItem permits GroupHeaderRow, ChildActivityRow, DirectMatchRow {}

  private record GroupHeaderRow(
      AppGroup group, boolean expanded, float topR, float bottomR, boolean gapAfter)
      implements RowItem {}

  private record ChildActivityRow(
      ActivityEntry entry, float topR, float bottomR, boolean gapAfter) implements RowItem {}

  private record DirectMatchRow(
      ActivityEntry entry, boolean customDirect, float topR, float bottomR, boolean gapAfter)
      implements RowItem {}

  private final ExecutorService iconWorker = Executors.newFixedThreadPool(2);
  private final LruCache<String, Bitmap> appIcons =
      new LruCache<>(4 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
          return value.getByteCount();
        }
      };

  private final Set<String> expandedPackages = new HashSet<>();
  private List<AppGroup> groups = List.of();
  private List<RowItem> visibleRows = List.of();
  private final RowsAdapter adapter = new RowsAdapter();

  private String currentSelection;
  private EditText searchInput;
  private ListView listView;
  private LinearLayout statusBox;
  private ProgressBar spinner;
  private TextView statusText;

  @Override
  protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    setTitle(R.string.choose_activity);
    currentSelection = getIntent().getStringExtra("current");

    if (saved != null) {
      ArrayList<String> exp = saved.getStringArrayList("expanded");
      if (exp != null) expandedPackages.addAll(exp);
    } else if (currentSelection != null && !currentSelection.isEmpty()) {
      ComponentName cn = ComponentName.unflattenFromString(currentSelection);
      if (cn != null) expandedPackages.add(cn.getPackageName());
    }

    LinearLayout root = column();
    root.setBackgroundColor(bg);
    root.setFocusableInTouchMode(true);

    LinearLayout bar = row();
    bar.setPadding(dp(16), dp(8), dp(16), dp(10));
    ImageButton back =
        circleIconButton(R.drawable.ic_arrow_back, getString(R.string.back), card, fg, this::finish);
    bar.addView(back, dp(40), dp(40));
    searchInput =
        buildSearchBar(
            bar,
            R.string.search_activity,
            q -> {
              if (!groups.isEmpty()) {
                rebuildRows(q);
                listView.setSelection(0);
              }
            });
    root.addView(bar);

    FrameLayout body = new FrameLayout(this);

    listView = new ListView(this);
    listView.setDivider(null);
    listView.setDividerHeight(0);
    listView.setSelector(android.R.color.transparent);
    listView.setClipToPadding(false);
    listView.setVerticalScrollBarEnabled(false);
    listView.setPadding(dp(16), dp(4), dp(16), dp(24));
    listView.setAdapter(adapter);
    listView.setOnItemClickListener(
        (p, v, pos, id) -> {
          RowItem item = visibleRows.get(pos);
          if (item instanceof GroupHeaderRow header) {
            if (header.group.entries.size() == 1) {
              pick(header.group.entries.get(0).component);
            } else {
              String pkg = header.group.packageName;
              if (!expandedPackages.remove(pkg)) expandedPackages.add(pkg);
              rebuildRows(searchInput.getText().toString());
            }
          } else if (item instanceof ChildActivityRow child) {
            pick(child.entry.component);
          } else if (item instanceof DirectMatchRow match) {
            pick(match.entry.component);
          }
        });
    body.addView(listView, new FrameLayout.LayoutParams(-1, -1));

    statusBox = column();
    statusBox.setGravity(Gravity.CENTER);
    statusBox.setPadding(dp(32), dp(32), dp(32), dp(32));
    spinner = new ProgressBar(this);
    spinner.setIndeterminateTintList(ColorStateList.valueOf(accent));
    statusBox.addView(spinner, dp(36), dp(36));
    statusText = text(getString(R.string.loading), 15f, muted);
    statusText.setGravity(Gravity.CENTER);
    statusText.setPadding(0, dp(14), 0, 0);
    statusBox.addView(statusText);
    body.addView(statusBox, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

    root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));

    root.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          Insets bars =
              insets.getInsets(
                  WindowInsets.Type.systemBars()
                      | WindowInsets.Type.displayCutout()
                      | WindowInsets.Type.ime());
          bar.setPadding(bars.left + dp(16), bars.top + dp(8), bars.right + dp(16), dp(10));
          listView.setPadding(
              bars.left + dp(16), dp(4), bars.right + dp(16), bars.bottom + dp(24));
          return insets;
        });
    setContentView(root);

    if (saved != null) {
      String q = saved.getString("query", "");
      if (!q.isEmpty()) searchInput.setText(q);
    }

    new Thread(() -> loadInstalledActivities(saved), "Activity scanner").start();
  }

  private void pick(String component) {
    setResult(RESULT_OK, new Intent().putExtra("component", component));
    finish();
  }

  private void loadInstalledActivities(Bundle saved) {
    PackageManager pm = getPackageManager();
    Set<ComponentName> launcherSet = new HashSet<>();
    Intent mainIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    for (ResolveInfo ri : pm.queryIntentActivities(mainIntent, 0)) {
      if (ri.activityInfo != null) {
        launcherSet.add(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name));
      }
    }

    List<AppGroup> loadedGroups = new ArrayList<>();
    for (PackageInfo pkg : pm.getInstalledPackages(PackageManager.GET_ACTIVITIES)) {
      if (pkg.activities == null
          || pkg.packageName.equals(Shortcut.APP)
          || pkg.applicationInfo == null
          || !pkg.applicationInfo.enabled) continue;

      List<ActivityEntry> entries = new ArrayList<>();
      String appLabel = null;
      for (ActivityInfo a : pkg.activities) {
        if (!a.enabled
            || !a.exported
            || (a.permission != null
                && pm.checkPermission(a.permission, Shortcut.APP)
                    != PackageManager.PERMISSION_GRANTED)) continue;
        if (appLabel == null) {
          appLabel = pkg.applicationInfo.loadLabel(pm).toString();
        }
        ComponentName cn = new ComponentName(pkg.packageName, a.name);
        String flat = cn.flattenToShortString();
        String shortName = EditorActivity.shortClassName(cn);
        boolean isLauncher = launcherSet.contains(cn);
        String searchable = (appLabel + " " + flat + " " + a.name).toLowerCase(Locale.ROOT);
        entries.add(
            new ActivityEntry(pkg.packageName, appLabel, flat, shortName, isLauncher, searchable));
      }
      if (!entries.isEmpty()) {
        entries.sort(
            Comparator.<ActivityEntry, Boolean>comparing(e -> !e.launcher)
                .thenComparing(ActivityEntry::shortName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ActivityEntry::component));
        loadedGroups.add(new AppGroup(pkg.packageName, appLabel, entries));
      }
    }

    loadedGroups.sort(
        Comparator.comparing(AppGroup::appLabel, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(AppGroup::packageName));

    runOnUiThread(
        () -> {
          if (isDestroyed() || isFinishing()) return;
          groups = loadedGroups;
          spinner.setVisibility(View.GONE);
          rebuildRows(searchInput.getText().toString());
          if (saved != null) {
            listView.setSelectionFromTop(saved.getInt("first"), saved.getInt("offset"));
          } else if (currentSelection != null && !currentSelection.isEmpty()) {
            scrollToCurrentSelection();
          }
        });
  }

  private void scrollToCurrentSelection() {
    for (int i = 0; i < visibleRows.size(); i++) {
      RowItem item = visibleRows.get(i);
      if (item instanceof ChildActivityRow c && c.entry.component.equals(currentSelection)) {
        listView.setSelectionFromTop(Math.max(0, i - 1), dp(24));
        return;
      }
      if (item instanceof GroupHeaderRow h
          && h.group.entries.size() == 1
          && h.group.entries.get(0).component.equals(currentSelection)) {
        listView.setSelectionFromTop(Math.max(0, i - 1), dp(24));
        return;
      }
    }
  }

  private void rebuildRows(String rawQuery) {
    String trimmed = rawQuery.trim();
    List<RowItem> rows = new ArrayList<>();

    if (trimmed.isEmpty()) {
      // Grouped browse mode: each AppGroup is a segmented card island!
      int gCount = groups.size();
      for (int gi = 0; gi < gCount; gi++) {
        AppGroup g = groups.get(gi);
        boolean single = g.entries.size() == 1;
        boolean expanded = !single && expandedPackages.contains(g.packageName);
        boolean lastGroup = gi == gCount - 1;
        if (!expanded) {
          // Standalone or grouped? Making consecutive collapsed apps segmented within one smooth list
          // or giving expanded apps their own card island looks super clean!
          float topR = (gi == 0 || isPrevExpanded(gi)) ? 22f : 4f;
          float botR = (lastGroup || isNextExpanded(gi)) ? 22f : 4f;
          boolean bigGap = !lastGroup && isNextExpanded(gi);
          rows.add(new GroupHeaderRow(g, false, topR, botR, bigGap));
        } else {
          // Expanded app forms its own highlighted island: header (22/4) + children (4/4 .. 4/22)
          rows.add(new GroupHeaderRow(g, true, 22f, 4f, false));
          int cCount = g.entries.size();
          for (int ci = 0; ci < cCount; ci++) {
            boolean lastChild = ci == cCount - 1;
            rows.add(
                new ChildActivityRow(
                    g.entries.get(ci),
                    4f,
                    lastChild ? 22f : 4f,
                    lastChild && !lastGroup));
          }
        }
      }
    } else {
      // Search mode: flat matching activities + optional direct component entry
      String[] words = trimmed.toLowerCase(Locale.ROOT).split("\\s+");
      List<ActivityEntry> matched = new ArrayList<>();
      boolean exactSeen = false;

      ComponentName directCn =
          trimmed.contains("/") ? ComponentName.unflattenFromString(trimmed) : null;
      String directFlat = directCn != null ? directCn.flattenToShortString() : null;

      for (AppGroup g : groups) {
        for (ActivityEntry e : g.entries) {
          if (directFlat != null && e.component.equals(directFlat)) exactSeen = true;
          boolean ok = true;
          for (String w : words) {
            if (!e.searchable.contains(w)) {
              ok = false;
              break;
            }
          }
          if (ok) matched.add(e);
        }
      }

      boolean includeCustomDirect =
          directCn != null
              && !exactSeen
              && Shortcut.accessible(this, new Intent().setComponent(directCn));

      int total = matched.size() + (includeCustomDirect ? 1 : 0);
      int idx = 0;
      if (includeCustomDirect) {
        ActivityEntry customEntry =
            new ActivityEntry(
                directCn.getPackageName(),
                getString(R.string.use_custom_component, directFlat),
                directFlat,
                EditorActivity.shortClassName(directCn),
                false,
                "");
        rows.add(
            new DirectMatchRow(
                customEntry, true, 22f, total == 1 ? 22f : 4f, false));
        idx++;
      }
      for (ActivityEntry e : matched) {
        float topR = idx == 0 ? 22f : 4f;
        float botR = idx == total - 1 ? 22f : 4f;
        rows.add(new DirectMatchRow(e, false, topR, botR, false));
        idx++;
      }
    }

    visibleRows = rows;
    adapter.notifyDataSetChanged();
    statusText.setText(R.string.no_match);
    statusBox.setVisibility(visibleRows.isEmpty() ? View.VISIBLE : View.GONE);
  }

  private boolean isPrevExpanded(int gi) {
    if (gi <= 0) return false;
    AppGroup prev = groups.get(gi - 1);
    return prev.entries.size() > 1 && expandedPackages.contains(prev.packageName);
  }

  private boolean isNextExpanded(int gi) {
    if (gi + 1 >= groups.size()) return false;
    AppGroup next = groups.get(gi + 1);
    return next.entries.size() > 1 && expandedPackages.contains(next.packageName);
  }

  private void bindAppIcon(ImageView target, String packageName) {
    target.setTag(packageName);
    Bitmap cached = appIcons.get(packageName);
    if (cached != null) {
      target.setImageBitmap(cached);
      return;
    }
    target.setImageDrawable(null);
    iconWorker.execute(
        () -> {
          try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(packageName, 0);
            Drawable d = ai.loadIcon(pm);
            int size = dp(40);
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, size, size);
            d.draw(new Canvas(bmp));
            appIcons.put(packageName, bmp);
            runOnUiThread(
                () -> {
                  if (!isDestroyed() && packageName.equals(target.getTag())) {
                    target.setImageBitmap(bmp);
                  }
                });
          } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
          }
        });
  }

  private final class RowsAdapter extends BaseAdapter {
    @Override
    public int getCount() {
      return visibleRows.size();
    }

    @Override
    public RowItem getItem(int position) {
      return visibleRows.get(position);
    }

    @Override
    public long getItemId(int position) {
      return position;
    }

    @Override
    public int getViewTypeCount() {
      return 3;
    }

    @Override
    public int getItemViewType(int position) {
      RowItem item = getItem(position);
      if (item instanceof GroupHeaderRow) return 0;
      if (item instanceof ChildActivityRow) return 1;
      return 2;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
      RowItem item = getItem(position);
      if (item instanceof GroupHeaderRow header) return bindGroupHeader(header, convertView);
      if (item instanceof ChildActivityRow child) return bindChildRow(child, convertView);
      return bindDirectMatch((DirectMatchRow) item, convertView);
    }

    private View bindGroupHeader(GroupHeaderRow row, View old) {
      HeaderHolder h;
      if (old == null) {
        LinearLayout wrap = column();
        LinearLayout cardRow = row();
        cardRow.setMinimumHeight(dp(68));
        cardRow.setPadding(dp(16), dp(12), dp(16), dp(12));

        ImageView icon = new ImageView(ActivityPickerActivity.this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        cardRow.addView(icon, dp(40), dp(40));

        LinearLayout texts = column();
        texts.setPadding(dp(14), 0, dp(10), 0);
        TextView title = mediumText("", 15.5f, fg);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(title);

        TextView sub = text("", 12.5f, muted);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        sub.setPadding(0, dp(2), 0, 0);
        texts.addView(sub);
        weight(cardRow, texts);

        TextView badge = mediumText(getString(R.string.launcher_badge), 11f, onSecondaryContainer);
        badge.setBackground(shape(secondaryContainer, 10f));
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(-2, -2);
        bLp.setMarginEnd(dp(8));
        cardRow.addView(badge, bLp);

        ImageView arrow = new ImageView(ActivityPickerActivity.this);
        arrow.setImageTintList(ColorStateList.valueOf(muted));
        cardRow.addView(arrow, dp(22), dp(22));

        wrap.addView(cardRow, new LinearLayout.LayoutParams(-1, -2));
        h = new HeaderHolder(wrap, cardRow, icon, title, sub, badge, arrow);
        wrap.setTag(h);
      } else {
        h = (HeaderHolder) old.getTag();
      }

      AppGroup g = row.group;
      boolean single = g.entries.size() == 1;
      ActivityEntry only = single ? g.entries.get(0) : null;
      boolean selected = single && only.component.equals(currentSelection);

      bindAppIcon(h.icon, g.packageName);
      h.title.setText(g.appLabel);

      if (single) {
        h.sub.setTypeface(Typeface.MONOSPACE);
        h.sub.setText(only.component);
        h.badge.setVisibility(only.launcher ? View.VISIBLE : View.GONE);
        h.arrow.setImageResource(R.drawable.ic_chevron_right);
        h.arrow.setRotation(0f);
      } else {
        h.sub.setTypeface(Typeface.DEFAULT);
        h.sub.setText(
            getResources().getQuantityString(R.plurals.activities_count, g.entries.size(), g.entries.size()));
        h.badge.setVisibility(View.GONE);
        h.arrow.setImageResource(R.drawable.ic_expand_more);
        h.arrow.setRotation(row.expanded ? 180f : 0f);
      }

      int fill = selected ? tint : (row.expanded ? cardHigh : card);
      GradientDrawable bgShape = shapeRadii(fill, row.topR, row.topR, row.bottomR, row.bottomR);
      if (selected) bgShape.setStroke(dp(1.5f), accent);
      h.cardRow.setBackground(rippleBg(bgShape));
      h.wrap.setPadding(0, row.expanded ? dp(6) : 0, 0, row.gapAfter ? dp(8) : dp(2));
      return h.wrap;
    }

    private View bindChildRow(ChildActivityRow row, View old) {
      ChildHolder h;
      if (old == null) {
        LinearLayout wrap = column();
        LinearLayout cardRow = row();
        cardRow.setMinimumHeight(dp(58));
        cardRow.setPadding(dp(24), dp(10), dp(16), dp(10));

        View dot = new View(ActivityPickerActivity.this);
        dot.setBackground(shape(outlineVariant, 4f));
        cardRow.addView(dot, dp(6), dp(6));

        LinearLayout texts = column();
        texts.setPadding(dp(16), 0, dp(10), 0);
        TextView title = mediumText("", 14.5f, fg);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(title);

        TextView sub = text("", 12f, muted);
        sub.setTypeface(Typeface.MONOSPACE);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        sub.setPadding(0, dp(2), 0, 0);
        texts.addView(sub);
        weight(cardRow, texts);

        TextView badge = mediumText(getString(R.string.launcher_badge), 11f, onSecondaryContainer);
        badge.setBackground(shape(secondaryContainer, 10f));
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        cardRow.addView(badge);

        wrap.addView(cardRow, new LinearLayout.LayoutParams(-1, -2));
        h = new ChildHolder(wrap, cardRow, dot, title, sub, badge);
        wrap.setTag(h);
      } else {
        h = (ChildHolder) old.getTag();
      }

      ActivityEntry e = row.entry;
      boolean selected = e.component.equals(currentSelection);
      h.title.setText(e.shortName);
      h.title.setTextColor(selected ? onTint : fg);
      h.sub.setText(e.component);
      h.dot.setBackground(shape(selected ? accent : outlineVariant, 4f));
      h.badge.setVisibility(e.launcher ? View.VISIBLE : View.GONE);

      GradientDrawable bgShape =
          shapeRadii(selected ? tint : card, row.topR, row.topR, row.bottomR, row.bottomR);
      if (selected) bgShape.setStroke(dp(1.5f), accent);
      h.cardRow.setBackground(rippleBg(bgShape));
      h.wrap.setPadding(0, 0, 0, row.gapAfter ? dp(8) : dp(2));
      return h.wrap;
    }

    private View bindDirectMatch(DirectMatchRow row, View old) {
      HeaderHolder h;
      if (old == null) {
        LinearLayout wrap = column();
        LinearLayout cardRow = row();
        cardRow.setMinimumHeight(dp(68));
        cardRow.setPadding(dp(16), dp(12), dp(16), dp(12));

        ImageView icon = new ImageView(ActivityPickerActivity.this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        cardRow.addView(icon, dp(40), dp(40));

        LinearLayout texts = column();
        texts.setPadding(dp(14), 0, dp(10), 0);
        TextView title = mediumText("", 15f, fg);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(title);

        TextView sub = text("", 12f, muted);
        sub.setTypeface(Typeface.MONOSPACE);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        sub.setPadding(0, dp(2), 0, 0);
        texts.addView(sub);
        weight(cardRow, texts);

        TextView badge = mediumText(getString(R.string.launcher_badge), 11f, onSecondaryContainer);
        badge.setBackground(shape(secondaryContainer, 10f));
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(-2, -2);
        bLp.setMarginEnd(dp(8));
        cardRow.addView(badge, bLp);

        ImageView arrow = chevronView();
        cardRow.addView(arrow, dp(22), dp(22));

        wrap.addView(cardRow, new LinearLayout.LayoutParams(-1, -2));
        h = new HeaderHolder(wrap, cardRow, icon, title, sub, badge, arrow);
        wrap.setTag(h);
      } else {
        h = (HeaderHolder) old.getTag();
      }

      ActivityEntry e = row.entry;
      boolean selected = e.component.equals(currentSelection);
      bindAppIcon(h.icon, e.packageName);
      h.title.setText(
          row.customDirect
              ? e.appLabel
              : getString(R.string.target_summary, e.appLabel, e.shortName));
      h.sub.setText(e.component);
      h.badge.setVisibility(e.launcher ? View.VISIBLE : View.GONE);

      GradientDrawable bgShape =
          shapeRadii(selected ? tint : card, row.topR, row.topR, row.bottomR, row.bottomR);
      if (selected) bgShape.setStroke(dp(1.5f), accent);
      h.cardRow.setBackground(rippleBg(bgShape));
      h.wrap.setPadding(0, 0, 0, dp(2));
      return h.wrap;
    }
  }

  private record HeaderHolder(
      LinearLayout wrap,
      LinearLayout cardRow,
      ImageView icon,
      TextView title,
      TextView sub,
      TextView badge,
      ImageView arrow) {}

  private record ChildHolder(
      LinearLayout wrap,
      LinearLayout cardRow,
      View dot,
      TextView title,
      TextView sub,
      TextView badge) {}

  @Override
  protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    out.putString("query", searchInput.getText().toString());
    out.putStringArrayList("expanded", new ArrayList<>(expandedPackages));
    out.putInt("first", listView.getFirstVisiblePosition());
    if (listView.getChildCount() > 0) {
      out.putInt("offset", listView.getChildAt(0).getTop() - listView.getPaddingTop());
    }
  }

  @Override
  protected void onDestroy() {
    iconWorker.shutdownNow();
    super.onDestroy();
  }
}
