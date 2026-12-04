package com.ypemc.keyguardshortcuts;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.*;

abstract class Screen extends Activity {
  LinearLayout page;
  int fg, muted, card, accent, tint;
  Context host;

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    boolean dark =
        (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    fg = dark ? 0xffe5ebe7 : 0xff18221e;
    muted = dark ? 0xffb4c2bb : 0xff45564f;
    accent = dark ? 0xffa4dbbc : 0xff225b43;
    tint = dark ? 0xff304a3d : 0xffd9efdf;
    card = dark ? 0xff222c26 : 0xffedf3ee;
    getWindow().getDecorView().setBackgroundColor(dark ? 0xff121915 : 0xfffafcf9);
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            dark
                ? 0
                : (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
    try {
      host = createPackageContext(SystemUiIcons.PACKAGE, 0);
    } catch (Exception ignored) {
    }
  }

  void layout() {
    ScrollView scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    scroll.setClipToPadding(false);
    page = column();
    page.setPadding(dp(20), dp(20), dp(20), dp(32));
    scroll.addView(page);
    showContent(scroll);
  }

  void showContent(View content) {
    content.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          android.graphics.Insets bars =
              insets.getInsets(
                  android.view.WindowInsets.Type.systemBars()
                      | android.view.WindowInsets.Type.displayCutout()
                      | android.view.WindowInsets.Type.ime());
          v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
          return insets;
        });
    setContentView(content);
  }

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  LinearLayout column() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  LinearLayout row() {
    LinearLayout l = new LinearLayout(this);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  TextView text(CharSequence s, int size, int color) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    return t;
  }

  void heading(String s) {
    TextView t = text(s, 32, fg);
    t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    page.addView(t);
  }

  void section(int id) {
    TextView t = text(getString(id), 15, accent);
    t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
    t.setPadding(0, dp(24), 0, dp(9));
    page.addView(t);
  }

  void note(int id) {
    TextView t = text(getString(id), 14, muted);
    t.setPadding(0, dp(6), 0, dp(8));
    page.addView(t);
  }

  GradientDrawable shape(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(radius));
    return d;
  }

  void styleRow(View v) {
    v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22008055), shape(card, 16), null));
    v.setPadding(dp(16), dp(12), dp(16), dp(12));
    v.setMinimumHeight(dp(60));
  }

  void addRow(LinearLayout parent, View v) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.bottomMargin = dp(4);
    parent.addView(v, lp);
  }

  ImageView image(String name) {
    ImageView i = new ImageView(this);
    if (host != null) {
      int res = host.getResources().getIdentifier(name, "drawable", "com.android.systemui");
      if (res != 0)
        try {
          i.setImageDrawable(host.getDrawable(res));
        } catch (RuntimeException ignored) {
        }
    }
    if (i.getDrawable() == null) i.setImageResource(android.R.drawable.ic_menu_view);
    i.setImageTintList(ColorStateList.valueOf(accent));
    i.setBackground(shape(tint, 15));
    i.setPadding(dp(10), dp(10), dp(10), dp(10));
    return i;
  }

  Button button(int label, boolean primary, Runnable click) {
    Button b = new Button(this);
    b.setAllCaps(false);
    b.setText(label);
    b.setMinHeight(dp(48));
    b.setTextColor(primary ? 0xffffffff : accent);
    b.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(0x33888888), shape(primary ? 0xff286248 : tint, 22), null));
    b.setOnClickListener(v -> click.run());
    return b;
  }

  void weight(LinearLayout parent, View v) {
    parent.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
  }
}
