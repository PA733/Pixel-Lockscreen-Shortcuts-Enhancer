package com.ypemc.keyguardshortcuts;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.Checkable;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.function.Consumer;

abstract class Screen extends Activity {
  static final PathInterpolator M3_EMPHASIZED = new PathInterpolator(0.2f, 0f, 0f, 1f);

  boolean dark;
  int bg, card, cardHigh, cardHighest;
  int fg, muted, accent, onAccent, tint, onTint;
  int secondaryContainer, onSecondaryContainer;
  int tertiaryContainer, onTertiaryContainer;
  int error, errorContainer, onErrorContainer;
  int outline, outlineVariant, ripple;
  Context host;

  LinearLayout page;
  ScrollView scrollView;

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    dark =
        (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;

    bg =
        getColor(
            dark
                ? android.R.color.system_surface_dark
                : android.R.color.system_surface_container_low_light);
    card =
        getColor(
            dark
                ? android.R.color.system_surface_container_dark
                : android.R.color.system_surface_container_lowest_light);
    cardHigh =
        getColor(
            dark
                ? android.R.color.system_surface_container_high_dark
                : android.R.color.system_surface_container_light);
    cardHighest =
        getColor(
            dark
                ? android.R.color.system_surface_container_highest_dark
                : android.R.color.system_surface_container_highest_light);

    fg = getColor(dark ? android.R.color.system_on_surface_dark : android.R.color.system_on_surface_light);
    muted =
        getColor(
            dark
                ? android.R.color.system_on_surface_variant_dark
                : android.R.color.system_on_surface_variant_light);
    accent = getColor(dark ? android.R.color.system_primary_dark : android.R.color.system_primary_light);
    onAccent =
        getColor(dark ? android.R.color.system_on_primary_dark : android.R.color.system_on_primary_light);
    tint =
        getColor(
            dark
                ? android.R.color.system_primary_container_dark
                : android.R.color.system_primary_container_light);
    onTint =
        getColor(
            dark
                ? android.R.color.system_on_primary_container_dark
                : android.R.color.system_on_primary_container_light);
    secondaryContainer =
        getColor(
            dark
                ? android.R.color.system_secondary_container_dark
                : android.R.color.system_secondary_container_light);
    onSecondaryContainer =
        getColor(
            dark
                ? android.R.color.system_on_secondary_container_dark
                : android.R.color.system_on_secondary_container_light);
    tertiaryContainer =
        getColor(
            dark
                ? android.R.color.system_tertiary_container_dark
                : android.R.color.system_tertiary_container_light);
    onTertiaryContainer =
        getColor(
            dark
                ? android.R.color.system_on_tertiary_container_dark
                : android.R.color.system_on_tertiary_container_light);
    error = getColor(dark ? android.R.color.system_error_dark : android.R.color.system_error_light);
    errorContainer =
        getColor(
            dark
                ? android.R.color.system_error_container_dark
                : android.R.color.system_error_container_light);
    onErrorContainer =
        getColor(
            dark
                ? android.R.color.system_on_error_container_dark
                : android.R.color.system_on_error_container_light);
    outline = getColor(dark ? android.R.color.system_outline_dark : android.R.color.system_outline_light);
    outlineVariant =
        getColor(
            dark
                ? android.R.color.system_outline_variant_dark
                : android.R.color.system_outline_variant_light);
    ripple = withAlpha(fg, 0x1C);

    getWindow().setDecorFitsSystemWindows(false);
    getWindow().getDecorView().setBackgroundColor(bg);
    WindowInsetsController controller = getWindow().getInsetsController();
    if (controller != null) {
      int mask =
          WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
              | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
      controller.setSystemBarsAppearance(dark ? 0 : mask, mask);
    }

    try {
      host = createPackageContext(SystemUiIcons.PACKAGE, 0);
    } catch (Exception ignored) {
    }
  }

  static int withAlpha(int color, int alpha) {
    return (color & 0x00ffffff) | ((alpha & 0xff) << 24);
  }

  static int blend(int from, int to, float fraction) {
    float f = Math.max(0f, Math.min(1f, fraction));
    float inv = 1f - f;
    int a = Math.round(Color.alpha(from) * inv + Color.alpha(to) * f);
    int r = Math.round(Color.red(from) * inv + Color.red(to) * f);
    int g = Math.round(Color.green(from) * inv + Color.green(to) * f);
    int b = Math.round(Color.blue(from) * inv + Color.blue(to) * f);
    return Color.argb(a, r, g, b);
  }

  int dp(float n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  float dpF(float n) {
    return n * getResources().getDisplayMetrics().density;
  }

  LinearLayout column() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  LinearLayout row() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.HORIZONTAL);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  void weight(LinearLayout parent, View v) {
    parent.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
  }

  TextView text(CharSequence s, float sizeSp, int color) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(sizeSp);
    t.setTextColor(color);
    return t;
  }

  TextView mediumText(CharSequence s, float sizeSp, int color) {
    TextView t = text(s, sizeSp, color);
    t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    return t;
  }

  GradientDrawable shape(int color, float radiusDp) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dpF(radiusDp));
    return d;
  }

  GradientDrawable shapeRadii(int color, float tl, float tr, float br, float bl) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    float rTl = dpF(tl), rTr = dpF(tr), rBr = dpF(br), rBl = dpF(bl);
    d.setCornerRadii(new float[] {rTl, rTl, rTr, rTr, rBr, rBr, rBl, rBl});
    return d;
  }

  RippleDrawable rippleBg(GradientDrawable content) {
    GradientDrawable mask = new GradientDrawable();
    mask.setColor(Color.WHITE);
    float[] radii = content.getCornerRadii();
    if (radii != null) mask.setCornerRadii(radii.clone());
    else mask.setCornerRadius(content.getCornerRadius());
    return new RippleDrawable(ColorStateList.valueOf(ripple), content, mask);
  }

  /**
   * Builds a standard scrollable screen with optional sticky top bar and optional sticky bottom bar.
   */
  FrameLayout scaffold(View topBar, View bottomBar) {
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(bg);

    LinearLayout shell = column();
    if (topBar != null) shell.addView(topBar, new LinearLayout.LayoutParams(-1, -2));

    scrollView = new ScrollView(this);
    scrollView.setFillViewport(true);
    scrollView.setClipToPadding(false);
    scrollView.setVerticalScrollBarEnabled(false);

    page = column();
    page.setPadding(dp(16), dp(8), dp(16), dp(28));
    scrollView.addView(page, new FrameLayout.LayoutParams(-1, -2));
    shell.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1f));

    if (bottomBar != null) shell.addView(bottomBar, new LinearLayout.LayoutParams(-1, -2));
    root.addView(shell, new FrameLayout.LayoutParams(-1, -1));

    root.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          Insets bars =
              insets.getInsets(
                  WindowInsets.Type.systemBars()
                      | WindowInsets.Type.displayCutout()
                      | WindowInsets.Type.ime());
          shell.setPadding(bars.left, bars.top, bars.right, 0);
          if (bottomBar != null) {
            bottomBar.setPadding(dp(16), dp(12), dp(16), Math.max(dp(16), bars.bottom + dp(12)));
            scrollView.setPadding(0, 0, 0, dp(8));
          } else {
            scrollView.setPadding(0, 0, 0, bars.bottom + dp(16));
          }
          return insets;
        });

    setContentView(root);
    return root;
  }

  /** Pixel Settings Expressive Top App Bar with circular container back button. */
  LinearLayout buildTopBar(CharSequence titleText, Runnable onBack, ImageButton trailingAction) {
    LinearLayout bar = row();
    bar.setMinimumHeight(dp(64));
    bar.setPadding(dp(16), dp(8), dp(16), dp(8));

    ImageButton back = circleIconButton(R.drawable.ic_arrow_back, getString(R.string.back), card, fg, onBack);
    bar.addView(back, dp(40), dp(40));

    TextView title = mediumText(titleText, 20, fg);
    title.setSingleLine(true);
    title.setEllipsize(TextUtils.TruncateAt.END);
    title.setPadding(dp(16), 0, dp(12), 0);
    weight(bar, title);

    if (trailingAction != null) {
      bar.addView(trailingAction, dp(40), dp(40));
    }
    return bar;
  }

  ImageButton circleIconButton(
      int drawableRes, CharSequence contentDesc, int fill, int iconTint, Runnable click) {
    ImageButton btn = new ImageButton(this);
    btn.setImageResource(drawableRes);
    btn.setImageTintList(ColorStateList.valueOf(iconTint));
    btn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    btn.setPadding(dp(8), dp(8), dp(8), dp(8));
    btn.setBackground(rippleBg(shape(fill, 20)));
    btn.setContentDescription(contentDesc);
    btn.setOnClickListener(v -> click.run());
    return btn;
  }

  TextView largeTitle(CharSequence s) {
    TextView t = mediumText(s, 30, fg);
    t.setPadding(dp(4), dp(20), dp(4), dp(12));
    page.addView(t);
    return t;
  }

  TextView sectionHeader(int resId) {
    TextView t = mediumText(getString(resId), 14, accent);
    t.setPadding(dp(8), dp(22), dp(8), dp(10));
    page.addView(t);
    return t;
  }

  /**
   * Expressive segmented card group container:
   * outer corners 24dp, inner corners 4dp, 2dp spacing between visible children.
   */
  LinearLayout cardGroup() {
    return column();
  }

  void addGroupItem(LinearLayout group, View item) {
    group.addView(item, new LinearLayout.LayoutParams(-1, -2));
  }

  void refreshGroupShapes(LinearLayout group) {
    refreshGroupShapes(group, card);
  }

  void refreshGroupShapes(LinearLayout group, int fillColor) {
    int visibleCount = 0;
    for (int i = 0; i < group.getChildCount(); i++) {
      if (group.getChildAt(i).getVisibility() != View.GONE) visibleCount++;
    }
    int seen = 0;
    for (int i = 0; i < group.getChildCount(); i++) {
      View child = group.getChildAt(i);
      if (child.getVisibility() == View.GONE) continue;
      float top = (seen == 0) ? 24f : 4f;
      float bottom = (seen == visibleCount - 1) ? 24f : 4f;
      GradientDrawable base = shapeRadii(fillColor, top, top, bottom, bottom);
      Object errorFlag = child.getTag(R.id.tag_card_error);
      if (Boolean.TRUE.equals(errorFlag)) {
        base.setStroke(dp(1.5f), error);
      }
      if (child.isClickable()) {
        child.setBackground(rippleBg(base));
      } else {
        child.setBackground(base);
      }
      LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
      lp.bottomMargin = (seen < visibleCount - 1) ? dp(2) : 0;
      child.setLayoutParams(lp);
      seen++;
    }
  }

  @SuppressLint("DiscouragedApi")
  Drawable systemUiDrawable(String name) {
    if (host != null && name != null && !name.isEmpty()) {
      int res = host.getResources().getIdentifier(name, "drawable", SystemUiIcons.PACKAGE);
      if (res != 0) {
        try {
          Drawable d = host.getDrawable(res);
          if (d != null) return d.mutate();
        } catch (RuntimeException ignored) {
        }
      }
    }
    return null;
  }

  ImageView shortcutBadge(String iconName, boolean activeTone) {
    ImageView i = new ImageView(this);
    Drawable d = systemUiDrawable(iconName);
    if (d != null) i.setImageDrawable(d);
    else i.setImageResource(android.R.drawable.ic_menu_view);
    i.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    int iconColor = activeTone ? onTint : muted;
    int bgColor = activeTone ? tint : cardHighest;
    i.setImageTintList(ColorStateList.valueOf(iconColor));
    i.setBackground(shape(bgColor, 14));
    int pad = dp(10);
    i.setPadding(pad, pad, pad, pad);
    return i;
  }

  ImageView chevronView() {
    ImageView c = new ImageView(this);
    c.setImageResource(R.drawable.ic_chevron_right);
    c.setImageTintList(ColorStateList.valueOf(muted));
    c.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return c;
  }

  Button filledButton(int labelRes, int iconRes, Runnable click) {
    Button b = new Button(this);
    b.setAllCaps(false);
    b.setText(labelRes);
    b.setTextSize(16);
    b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    b.setMinHeight(dp(56));
    b.setTextColor(onAccent);
    b.setPadding(dp(24), dp(12), dp(24), dp(12));
    if (iconRes != 0) {
      Drawable d = getDrawable(iconRes);
      if (d != null) {
        d = d.mutate();
        d.setTint(onAccent);
        d.setBounds(0, 0, dp(20), dp(20));
        b.setCompoundDrawablesRelative(d, null, null, null);
        b.setCompoundDrawablePadding(dp(8));
      }
    }
    b.setStateListAnimator(null);
    b.setBackground(rippleBg(shape(accent, 28)));
    b.setOnClickListener(v -> click.run());
    return b;
  }

  LinearLayout tonalChipButton(int labelRes, int iconRes, Runnable click) {
    LinearLayout chip = row();
    chip.setClickable(true);
    chip.setFocusable(true);
    chip.setBackground(rippleBg(shape(secondaryContainer, 20)));
    chip.setPadding(dp(16), dp(10), dp(16), dp(10));
    if (iconRes != 0) {
      ImageView ic = new ImageView(this);
      ic.setImageResource(iconRes);
      ic.setImageTintList(ColorStateList.valueOf(onSecondaryContainer));
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(18), dp(18));
      lp.setMarginEnd(dp(8));
      chip.addView(ic, lp);
    }
    TextView lbl = mediumText(getString(labelRes), 14, onSecondaryContainer);
    chip.addView(lbl);
    chip.setOnClickListener(v -> click.run());
    return chip;
  }

  /** Material 3 Pill Search Bar used by IconPickerActivity and ActivityPickerActivity. */
  EditText buildSearchBar(LinearLayout parentBar, int hintRes, Consumer<String> onQueryChanged) {
    LinearLayout box = row();
    box.setMinimumHeight(dp(48));
    box.setPadding(dp(14), 0, dp(8), 0);
    box.setBackground(shape(dark ? cardHigh : card, 24));

    ImageView icon = new ImageView(this);
    icon.setImageResource(R.drawable.ic_search);
    icon.setImageTintList(ColorStateList.valueOf(muted));
    box.addView(icon, dp(20), dp(20));

    EditText input = new EditText(this);
    input.setBackground(null);
    input.setSingleLine(true);
    input.setHint(hintRes);
    input.setHintTextColor(muted);
    input.setTextColor(fg);
    input.setTextSize(16);
    input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    input.setPadding(dp(10), dp(10), dp(6), dp(10));
    weight(box, input);

    ImageButton clear =
        circleIconButton(
            R.drawable.ic_close,
            getString(R.string.clear_search),
            Color.TRANSPARENT,
            muted,
            () -> input.setText(""));
    clear.setVisibility(View.GONE);
    box.addView(clear, dp(36), dp(36));

    input.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            String q = s.toString();
            clear.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
            onQueryChanged.accept(q);
          }
        });
    input.setOnEditorActionListener(
        (v, actionId, ev) -> {
          if (actionId == EditorInfo.IME_ACTION_SEARCH) {
            input.clearFocus();
            android.view.inputmethod.InputMethodManager imm =
                getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
            return true;
          }
          return false;
        });

    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1f);
    lp.setMarginStart(dp(10));
    parentBar.addView(box, lp);
    return input;
  }

  void styleDialog(AlertDialog dialog) {
    if (dialog.getWindow() != null) {
      dialog.getWindow().setBackgroundDrawable(shape(dark ? cardHigh : card, 28));
    }
  }

  /** Animated Material Design 3 Switch (52dp x 32dp pill track with morphing thumb & checkmark). */
  final class M3Switch extends View implements Checkable {
    private boolean checked;
    private float progress;
    private float pressProgress;
    private ValueAnimator animator;
    private ValueAnimator pressAnimator;
    private Consumer<Boolean> listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final Path checkPath = new Path();

    M3Switch(boolean initialChecked) {
      super(Screen.this);
      this.checked = initialChecked;
      this.progress = initialChecked ? 1f : 0f;
      checkPaint.setStyle(Paint.Style.STROKE);
      checkPaint.setStrokeCap(Paint.Cap.ROUND);
      checkPaint.setStrokeJoin(Paint.Join.ROUND);
      setClickable(true);
      setFocusable(true);
    }

    void setOnCheckedChanged(Consumer<Boolean> listener) {
      this.listener = listener;
    }

    @Override
    public void setChecked(boolean value) {
      setChecked(value, isAttachedToWindow());
    }

    void setChecked(boolean value, boolean animate) {
      if (this.checked == value && (animator == null || !animator.isRunning())) {
        progress = value ? 1f : 0f;
        invalidate();
        return;
      }
      this.checked = value;
      if (animator != null) animator.cancel();
      float target = value ? 1f : 0f;
      if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
        progress = target;
        invalidate();
      } else {
        animator = ValueAnimator.ofFloat(progress, target);
        animator.setDuration(200);
        animator.setInterpolator(M3_EMPHASIZED);
        animator.addUpdateListener(
            a -> {
              progress = (float) a.getAnimatedValue();
              invalidate();
            });
        animator.start();
      }
      sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
      if (listener != null) listener.accept(checked);
    }

    @Override
    public boolean isChecked() {
      return checked;
    }

    @Override
    public void toggle() {
      setChecked(!checked);
    }

    @Override
    public boolean performClick() {
      toggle();
      return super.performClick();
    }

    @Override
    protected void drawableStateChanged() {
      super.drawableStateChanged();
      animatePress(isPressed() ? 1f : 0f);
    }

    private void animatePress(float target) {
      if (pressAnimator != null) pressAnimator.cancel();
      if (!ValueAnimator.areAnimatorsEnabled()) {
        pressProgress = target;
        invalidate();
        return;
      }
      pressAnimator = ValueAnimator.ofFloat(pressProgress, target);
      pressAnimator.setDuration(120);
      pressAnimator.addUpdateListener(
          a -> {
            pressProgress = (float) a.getAnimatedValue();
            invalidate();
          });
      pressAnimator.start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
      setMeasuredDimension(dp(52), dp(32));
    }

    @Override
    protected void onDraw(Canvas canvas) {
      float w = getWidth();
      float h = getHeight();
      float stroke = dpF(2f) * (1f - progress);
      float inset = stroke / 2f + dpF(0.5f);
      trackRect.set(inset, inset, w - inset, h - inset);
      float trackRadius = trackRect.height() / 2f;

      int trackColor = blend(cardHighest, accent, progress);
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(trackColor);
      canvas.drawRoundRect(trackRect, trackRadius, trackRadius, paint);

      if (stroke > 0.2f) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(withAlpha(outline, Math.round(255 * (1f - progress))));
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, paint);
      }

      float cx = dpF(16f) + (dpF(36f) - dpF(16f)) * progress;
      float cy = h / 2f;
      float baseRadius = dpF(8f) + (dpF(12f) - dpF(8f)) * progress;
      float thumbRadius = baseRadius + (dpF(14f) - baseRadius) * pressProgress;
      int thumbColor = blend(outline, onAccent, progress);

      paint.setStyle(Paint.Style.FILL);
      paint.setColor(thumbColor);
      canvas.drawCircle(cx, cy, thumbRadius, paint);

      if (progress > 0.25f) {
        float checkAlpha = Math.min(1f, (progress - 0.25f) / 0.75f);
        checkPaint.setColor(withAlpha(accent, Math.round(255 * checkAlpha)));
        checkPaint.setStrokeWidth(dpF(2f));
        float s = dpF(4.8f);
        checkPath.reset();
        checkPath.moveTo(cx - s * 0.85f, cy + s * 0.05f);
        checkPath.lineTo(cx - s * 0.18f, cy + s * 0.72f);
        checkPath.lineTo(cx + s * 0.95f, cy - s * 0.62f);
        canvas.drawPath(checkPath, checkPaint);
      }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
      super.onInitializeAccessibilityNodeInfo(info);
      info.setClassName(Switch.class.getName());
      info.setCheckable(true);
      info.setChecked(checked);
    }
  }

  /** Animated Material Design 3 Radio indicator (20dp outer ring + 10dp animated center dot). */
  final class M3Radio extends View {
    private boolean selected;
    private float progress;
    private ValueAnimator animator;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    M3Radio(boolean initialSelected) {
      super(Screen.this);
      this.selected = initialSelected;
      this.progress = initialSelected ? 1f : 0f;
      setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setRadioSelected(boolean value, boolean animate) {
      if (this.selected == value && (animator == null || !animator.isRunning())) {
        progress = value ? 1f : 0f;
        invalidate();
        return;
      }
      this.selected = value;
      if (animator != null) animator.cancel();
      float target = value ? 1f : 0f;
      if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
        progress = target;
        invalidate();
      } else {
        animator = ValueAnimator.ofFloat(progress, target);
        animator.setDuration(200);
        animator.setInterpolator(M3_EMPHASIZED);
        animator.addUpdateListener(
            a -> {
              progress = (float) a.getAnimatedValue();
              invalidate();
            });
        animator.start();
      }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
      setMeasuredDimension(dp(24), dp(24));
    }

    @Override
    protected void onDraw(Canvas canvas) {
      float cx = getWidth() / 2f;
      float cy = getHeight() / 2f;
      int ringColor = blend(muted, accent, progress);
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(dpF(2f));
      paint.setColor(ringColor);
      canvas.drawCircle(cx, cy, dpF(9f), paint);

      if (progress > 0.01f) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(accent);
        canvas.drawCircle(cx, cy, dpF(5f) * progress, paint);
      }
    }
  }
}
