package com.ypemc.keyguardshortcuts;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

public final class MainActivity extends Screen {
  private LinearLayout customHost;
  private LinearLayout builtinHost;
  private LinearLayout fab;

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    FrameLayout root = scaffold(null, null);
    page.setPadding(dp(16), dp(8), dp(16), dp(96));

    largeTitle(getString(R.string.app_name));
    page.addView(buildHintBanner());

    sectionHeader(R.string.custom_shortcuts);
    customHost = column();
    page.addView(customHost);

    sectionHeader(R.string.built_in);
    builtinHost = column();
    page.addView(builtinHost);

    fab = buildExtendedFab();
    FrameLayout.LayoutParams fabLp =
        new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
    fabLp.setMargins(dp(16), dp(16), dp(16), dp(16));
    root.addView(fab, fabLp);

    root.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          Insets bars =
              insets.getInsets(
                  WindowInsets.Type.systemBars()
                      | WindowInsets.Type.displayCutout()
                      | WindowInsets.Type.ime());
          root.getChildAt(0).setPadding(bars.left, bars.top, bars.right, 0);
          scrollView.setPadding(0, 0, 0, bars.bottom + dp(24));
          FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) fab.getLayoutParams();
          lp.setMargins(
              bars.left + dp(16),
              dp(16),
              bars.right + dp(16),
              bars.bottom + dp(16));
          fab.setLayoutParams(lp);
          return insets;
        });
  }

  @Override
  protected void onResume() {
    super.onResume();
    refreshLists();
  }

  private View buildHintBanner() {
    LinearLayout banner = column();
    banner.setBackground(shape(card, 24f));
    banner.setPadding(dp(16), dp(16), dp(16), dp(16));

    LinearLayout topRow = row();
    topRow.setGravity(Gravity.CENTER_VERTICAL);

    ImageView icon = new ImageView(this);
    icon.setImageResource(R.drawable.ic_lockscreen_hint);
    icon.setImageTintList(ColorStateList.valueOf(onSecondaryContainer));
    icon.setBackground(shape(secondaryContainer, 12f));
    icon.setPadding(dp(8), dp(8), dp(8), dp(8));
    topRow.addView(icon, dp(40), dp(40));

    TextView desc = text(getString(R.string.place_hint), 14f, muted);
    desc.setLineSpacing(0f, 1.15f);
    desc.setPadding(dp(14), 0, 0, 0);
    weight(topRow, desc);
    banner.addView(topRow);

    Intent pickerIntent = findWallpaperPickerIntent();
    if (pickerIntent != null) {
      LinearLayout actions = row();
      actions.setGravity(Gravity.END);
      actions.setPadding(0, dp(12), 0, 0);
      actions.addView(
          tonalChipButton(
              R.string.open_wallpaper_settings,
              0,
              () -> {
                try {
                  startActivity(pickerIntent);
                } catch (RuntimeException ignored) {
                }
              }));
      banner.addView(actions);
    }
    return banner;
  }

  private Intent findWallpaperPickerIntent() {
    PackageManager pm = getPackageManager();
    Intent[] candidates = {
      new Intent()
          .setClassName(
              "com.google.android.apps.wallpaper",
              "com.android.wallpaper.picker.CustomizationPickerActivity"),
      new Intent("android.settings.LOCK_SCREEN_SETTINGS"),
      new Intent(Intent.ACTION_SET_WALLPAPER).setPackage("com.google.android.apps.wallpaper")
    };
    for (Intent candidate : candidates) {
      if (pm.resolveActivity(candidate, 0) != null) return candidate;
    }
    return null;
  }

  private LinearLayout buildExtendedFab() {
    LinearLayout btn = row();
    btn.setClickable(true);
    btn.setFocusable(true);
    btn.setMinimumHeight(dp(56));
    btn.setPadding(dp(20), dp(16), dp(24), dp(16));
    btn.setElevation(dpF(6f));
    btn.setBackground(rippleBg(shape(accent, 18f)));

    ImageView plus = new ImageView(this);
    plus.setImageResource(R.drawable.ic_add);
    plus.setImageTintList(ColorStateList.valueOf(onAccent));
    LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(24), dp(24));
    icLp.setMarginEnd(dp(10));
    btn.addView(plus, icLp);

    TextView label = mediumText(getString(R.string.add_shortcut), 15f, onAccent);
    btn.addView(label);

    btn.setOnClickListener(v -> open(null));
    return btn;
  }

  private void refreshLists() {
    customHost.removeAllViews();
    List<Shortcut> customItems = Catalog.custom(this);
    if (customItems.isEmpty()) {
      customHost.addView(buildEmptyCustomCard());
      fab.setVisibility(View.GONE);
    } else {
      LinearLayout group = cardGroup();
      for (Shortcut s : customItems) addGroupItem(group, buildShortcutRow(s));
      refreshGroupShapes(group);
      customHost.addView(group);
      fab.setVisibility(View.VISIBLE);
    }

    builtinHost.removeAllViews();
    LinearLayout builtinGroup = cardGroup();
    for (Shortcut s : Shortcut.builtins(this)) addGroupItem(builtinGroup, buildShortcutRow(s));
    refreshGroupShapes(builtinGroup);
    builtinHost.addView(builtinGroup);
  }

  private View buildEmptyCustomCard() {
    LinearLayout empty = column();
    empty.setGravity(Gravity.CENTER_HORIZONTAL);
    empty.setBackground(shape(card, 24f));
    empty.setPadding(dp(24), dp(28), dp(24), dp(24));

    ImageView badge = shortcutBadge(SystemUiIcons.DEFAULT, true);
    empty.addView(badge, dp(52), dp(52));

    TextView title = mediumText(getString(R.string.empty_custom_title), 17f, fg);
    title.setGravity(Gravity.CENTER);
    title.setPadding(0, dp(14), 0, dp(6));
    empty.addView(title);

    TextView desc = text(getString(R.string.empty_custom_desc), 14f, muted);
    desc.setGravity(Gravity.CENTER);
    desc.setLineSpacing(0f, 1.15f);
    desc.setPadding(0, 0, 0, dp(20));
    empty.addView(desc);

    Button addBtn = filledButton(R.string.add_shortcut, R.drawable.ic_add, () -> open(null));
    empty.addView(addBtn, new LinearLayout.LayoutParams(-2, -2));
    return empty;
  }

  private View buildShortcutRow(Shortcut s) {
    boolean ready = s.available(this);
    LinearLayout r = row();
    r.setClickable(true);
    r.setFocusable(true);
    r.setMinimumHeight(dp(72));
    r.setPadding(dp(16), dp(14), dp(16), dp(14));

    r.addView(shortcutBadge(s.icon, ready), dp(44), dp(44));

    LinearLayout labels = column();
    labels.setPadding(dp(16), 0, dp(12), 0);

    TextView title = mediumText(s.title, 16f, ready || s.custom() ? fg : muted);
    title.setSingleLine(true);
    title.setEllipsize(TextUtils.TruncateAt.END);
    labels.addView(title);

    String subtitleText;
    int subtitleColor = muted;
    if (!ready) {
      subtitleText = getString(R.string.not_installed);
      if (s.custom()) subtitleColor = error;
    } else {
      String typePart = getString(s.toggle() ? R.string.meta_toggle : R.string.meta_oneshot);
      String lockPart = getString(s.unlock ? R.string.meta_unlock : R.string.meta_direct);
      subtitleText = getString(R.string.target_summary, typePart, lockPart);
    }
    TextView subtitle = text(subtitleText, 13f, subtitleColor);
    subtitle.setSingleLine(true);
    subtitle.setEllipsize(TextUtils.TruncateAt.END);
    subtitle.setPadding(0, dp(2), 0, 0);
    labels.addView(subtitle);

    weight(r, labels);
    r.addView(chevronView(), dp(24), dp(24));
    r.setOnClickListener(v -> open(s.id));
    return r;
  }

  private void open(String id) {
    startActivity(new Intent(this, EditorActivity.class).putExtra("id", id));
  }
}
