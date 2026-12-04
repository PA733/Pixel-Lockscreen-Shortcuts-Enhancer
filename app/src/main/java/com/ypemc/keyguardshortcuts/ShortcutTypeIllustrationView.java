package com.ypemc.keyguardshortcuts;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Pixel Settings-style animated phone illustration demonstrating the behavioral difference between
 * a stateless One-shot shortcut and a stateful On/off toggle shortcut on the lock screen.
 */
@SuppressLint("ViewConstructor")
final class ShortcutTypeIllustrationView extends LinearLayout {
  private final Screen screen;
  private final PhoneCanvas phoneCanvas;
  private final TextView captionPill;

  private boolean toggleMode;
  private Drawable shortcutIcon;
  private ValueAnimator loopAnimator;
  private ValueAnimator modeSwitchPop;
  private float popScale = 1f;
  private float t; // Normalized timeline [0..1]
  private int lastCaptionRes;
  private boolean lastCaptionHighlighted;

  ShortcutTypeIllustrationView(Screen screen, String initialIconName, boolean initialToggle) {
    super(screen);
    this.screen = screen;
    this.toggleMode = initialToggle;
    setOrientation(VERTICAL);
    setGravity(Gravity.CENTER_HORIZONTAL);
    setPadding(0, screen.dp(6), 0, screen.dp(14));

    phoneCanvas = new PhoneCanvas();
    addView(phoneCanvas, new LayoutParams(screen.dp(156), screen.dp(224)));

    captionPill = screen.mediumText("", 12.5f, screen.muted);
    captionPill.setGravity(Gravity.CENTER);
    captionPill.setSingleLine(true);
    captionPill.setPadding(screen.dp(14), screen.dp(6), screen.dp(14), screen.dp(6));
    LayoutParams pillLp = new LayoutParams(-2, -2);
    pillLp.topMargin = screen.dp(8);
    addView(captionPill, pillLp);

    setIconName(initialIconName);
    updateCaptionForTime(0f, true);

    setClickable(true);
    setFocusable(true);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    setOnClickListener(v -> restartAnimation(true));
  }

  void setIconName(String iconName) {
    Drawable d = screen.systemUiDrawable(iconName);
    if (d == null) {
      Drawable fallback = screen.getDrawable(android.R.drawable.ic_menu_view);
      if (fallback != null) d = fallback.mutate();
    }
    shortcutIcon = d;
    phoneCanvas.invalidate();
  }

  void setToggleMode(boolean toggle, boolean animateSwitch) {
    if (this.toggleMode == toggle && loopAnimator != null) return;
    this.toggleMode = toggle;
    restartAnimation(animateSwitch);
  }

  private void restartAnimation(boolean bounce) {
    stopLoop();
    if (bounce && ValueAnimator.areAnimatorsEnabled()) {
      if (modeSwitchPop != null) modeSwitchPop.cancel();
      modeSwitchPop = ValueAnimator.ofFloat(0.95f, 1.0f);
      modeSwitchPop.setDuration(260);
      modeSwitchPop.setInterpolator(Screen.M3_EMPHASIZED);
      modeSwitchPop.addUpdateListener(
          a -> {
            popScale = (float) a.getAnimatedValue();
            phoneCanvas.invalidate();
          });
      modeSwitchPop.start();
    } else {
      popScale = 1f;
    }
    startLoop();
  }

  private void startLoop() {
    if (!isAttachedToWindow() || getVisibility() != VISIBLE) return;
    if (!ValueAnimator.areAnimatorsEnabled()) {
      t = toggleMode ? 0.36f : 0.55f;
      updateCaptionForTime(t, true);
      phoneCanvas.invalidate();
      return;
    }
    if (loopAnimator != null) loopAnimator.cancel();
    loopAnimator = ValueAnimator.ofFloat(0f, 1f);
    loopAnimator.setDuration(toggleMode ? 4800L : 3200L);
    loopAnimator.setInterpolator(new LinearInterpolator());
    loopAnimator.setRepeatCount(ValueAnimator.INFINITE);
    loopAnimator.setRepeatMode(ValueAnimator.RESTART);
    loopAnimator.addUpdateListener(
        a -> {
          t = (float) a.getAnimatedValue();
          updateCaptionForTime(t, false);
          phoneCanvas.invalidate();
        });
    loopAnimator.start();
  }

  private void stopLoop() {
    if (loopAnimator != null) {
      loopAnimator.cancel();
      loopAnimator = null;
    }
  }

  private void updateCaptionForTime(float time, boolean force) {
    int res;
    boolean highlighted = false;
    if (!toggleMode) {
      if (time >= 0.38f && time < 0.84f) {
        res = R.string.anim_oneshot_open;
        highlighted = true;
      } else {
        res = R.string.anim_oneshot_idle;
      }
    } else {
      if (time < 0.28f) {
        res = R.string.anim_toggle_idle;
      } else if (time < 0.56f) {
        res = R.string.anim_toggle_on;
        highlighted = true;
      } else if (time < 0.80f) {
        res = R.string.anim_toggle_off;
      } else {
        res = R.string.anim_toggle_idle;
      }
    }
    if (force || res != lastCaptionRes || highlighted != lastCaptionHighlighted) {
      lastCaptionRes = res;
      lastCaptionHighlighted = highlighted;
      captionPill.setText(res);
      captionPill.setTextColor(highlighted ? screen.onTint : screen.muted);
      captionPill.setBackground(
          screen.shape(highlighted ? screen.tint : screen.card, 16f));
    }
  }

  @Override
  protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    startLoop();
  }

  @Override
  protected void onDetachedFromWindow() {
    stopLoop();
    if (modeSwitchPop != null) modeSwitchPop.cancel();
    super.onDetachedFromWindow();
  }

  @Override
  protected void onVisibilityChanged(View changedView, int visibility) {
    super.onVisibilityChanged(changedView, visibility);
    if (visibility == VISIBLE) startLoop();
    else stopLoop();
  }

  private static float clamp01(float v) {
    return v < 0f ? 0f : (v > 1f ? 1f : v);
  }

  private static float range(float value, float start, float end) {
    if (end <= start) return 0f;
    return clamp01((value - start) / (end - start));
  }

  private static float ease(float v) {
    return Screen.M3_EMPHASIZED.getInterpolation(clamp01(v));
  }

  private final class PhoneCanvas extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF phoneRect = new RectF();
    private final RectF screenRect = new RectF();
    private final RectF tempRect = new RectF();
    private final Path screenClip = new Path();
    private LinearGradient wallpaperShader;
    private int cachedHeight;

    PhoneCanvas() {
      super(ShortcutTypeIllustrationView.this.screen);
      clockPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
      clockPaint.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    protected void onDraw(Canvas canvas) {
      int vw = getWidth();
      int vh = getHeight();
      if (vw <= 0 || vh <= 0) return;

      canvas.save();
      canvas.scale(popScale, popScale, vw / 2f, vh / 2f);

      float phoneW = screen.dpF(116f);
      float phoneH = screen.dpF(212f);
      float left = (vw - phoneW) / 2f;
      float top = (vh - phoneH) / 2f;
      phoneRect.set(left, top, left + phoneW, top + phoneH);

      // Hardware side buttons (matching Pixel Settings phone illustration)
      int frameStrokeColor = screen.dark ? 0xFF8E929B : 0xFF727780;
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(frameStrokeColor);
      float btnLeft = phoneRect.right - screen.dpF(0.5f);
      float btnRight = phoneRect.right + screen.dpF(2.6f);
      tempRect.set(
          btnLeft,
          phoneRect.top + screen.dpF(54f),
          btnRight,
          phoneRect.top + screen.dpF(68f));
      canvas.drawRoundRect(tempRect, screen.dpF(1.5f), screen.dpF(1.5f), paint);
      tempRect.set(
          btnLeft,
          phoneRect.top + screen.dpF(78f),
          btnRight,
          phoneRect.top + screen.dpF(104f));
      canvas.drawRoundRect(tempRect, screen.dpF(1.5f), screen.dpF(1.5f), paint);

      // Phone bezel fill + metallic border
      float outerR = screen.dpF(18f);
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(0xFF0A0C10);
      canvas.drawRoundRect(phoneRect, outerR, outerR, paint);

      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(screen.dpF(1.6f));
      paint.setColor(frameStrokeColor);
      canvas.drawRoundRect(phoneRect, outerR, outerR, paint);

      // Inner display viewport (matching Pixel Settings asymmetric bottom chin)
      screenRect.set(
          phoneRect.left + screen.dpF(9.5f),
          phoneRect.top + screen.dpF(13f),
          phoneRect.right - screen.dpF(9.5f),
          phoneRect.bottom - screen.dpF(22f));
      float innerR = screen.dpF(11f);
      screenClip.reset();
      screenClip.addRoundRect(screenRect, innerR, innerR, Path.Direction.CW);

      if (wallpaperShader == null || cachedHeight != vh) {
        cachedHeight = vh;
        int topWall = Screen.blend(0xFF1F2532, screen.tint, 0.28f);
        int botWall = Screen.blend(0xFF12161F, screen.accent, 0.10f);
        wallpaperShader =
            new LinearGradient(
                0, screenRect.top, 0, screenRect.bottom, topWall, botWall, Shader.TileMode.CLAMP);
      }

      // Compute animation state variables
      float pressProgress = 0f; // [0..1] finger holding shortcut
      float touchAlpha = 0f; // [0..1] finger dot visibility
      float activeProgress = 0f; // [0..1] toggle ON persistent highlight
      float sheetProgress = 0f; // [0..1] one-shot activity window open
      float pulseProgress = 0f; // [0..1] ripple ring upon trigger

      if (!toggleMode) {
        // ONE-SHOT TIMELINE:
        // 0.08..0.18 finger lands | 0.18..0.38 press hold | 0.38..0.52 activity opens
        // 0.52..0.76 activity stays open | 0.76..0.90 closes back to stateless lockscreen
        if (t >= 0.08f && t < 0.42f) {
          float enter = ease(range(t, 0.08f, 0.18f));
          float exit = 1f - ease(range(t, 0.36f, 0.42f));
          touchAlpha = Math.min(enter, exit);
          pressProgress = ease(range(t, 0.14f, 0.36f)) * exit;
        }
        if (t >= 0.36f && t < 0.90f) {
          float open = ease(range(t, 0.36f, 0.52f));
          float close = 1f - ease(range(t, 0.76f, 0.90f));
          sheetProgress = Math.min(open, close);
        }
        if (t >= 0.34f && t < 0.54f) {
          pulseProgress = range(t, 0.34f, 0.54f);
        }
      } else {
        // ON/OFF SWITCH TIMELINE:
        // 0.06..0.26 1st press | 0.25..0.33 morphs to ON | 0.33..0.56 stays ON!
        // 0.56..0.76 2nd press | 0.75..0.84 morphs to OFF | 0.84..1.00 stays OFF
        if (t >= 0.06f && t < 0.30f) {
          float enter = ease(range(t, 0.06f, 0.14f));
          float exit = 1f - ease(range(t, 0.25f, 0.30f));
          touchAlpha = Math.min(enter, exit);
          pressProgress = ease(range(t, 0.11f, 0.25f)) * exit;
        } else if (t >= 0.56f && t < 0.80f) {
          float enter = ease(range(t, 0.56f, 0.64f));
          float exit = 1f - ease(range(t, 0.75f, 0.80f));
          touchAlpha = Math.min(enter, exit);
          pressProgress = ease(range(t, 0.61f, 0.75f)) * exit;
        }

        if (t >= 0.25f && t < 0.84f) {
          float turnOn = ease(range(t, 0.25f, 0.33f));
          float turnOff = 1f - ease(range(t, 0.75f, 0.84f));
          activeProgress = Math.min(turnOn, turnOff);
        }

        if (t >= 0.24f && t < 0.42f) {
          pulseProgress = range(t, 0.24f, 0.42f);
        } else if (t >= 0.74f && t < 0.92f) {
          pulseProgress = range(t, 0.74f, 0.92f);
        }
      }

      // Shortcut button coordinates inside lock screen
      float btnRadius = screen.dpF(13.5f);
      float leftShortcutX = screenRect.left + screen.dpF(21f);
      float rightShortcutX = screenRect.right - screen.dpF(21f);
      float shortcutY = screenRect.bottom - screen.dpF(20f);

      // Draw clipped screen content
      int sc = canvas.save();
      canvas.clipPath(screenClip);

      // 1. Lock screen wallpaper
      paint.setStyle(Paint.Style.FILL);
      paint.setShader(wallpaperShader);
      canvas.drawRect(screenRect, paint);
      paint.setShader(null);

      // Subtle active ambient glow when ON in toggle mode
      if (activeProgress > 0.01f) {
        paint.setColor(Screen.withAlpha(screen.accent, Math.round(45 * activeProgress)));
        canvas.drawCircle(rightShortcutX, shortcutY, screen.dpF(56f) * activeProgress, paint);
      }

      // 2. Lock screen status pill / padlock & clock
      float centerX = screenRect.centerX();
      if (activeProgress > 0.02f) {
        // Active live-state pill at top (e.g. recording / switch active indicator)
        float pillW = screen.dpF(48f) * (0.6f + 0.4f * activeProgress);
        float pillH = screen.dpF(11f);
        float pillTop = screenRect.top + screen.dpF(9f);
        tempRect.set(centerX - pillW / 2f, pillTop, centerX + pillW / 2f, pillTop + pillH);
        paint.setColor(Screen.withAlpha(screen.accent, Math.round(235 * activeProgress)));
        canvas.drawRoundRect(tempRect, pillH / 2f, pillH / 2f, paint);

        paint.setColor(Screen.withAlpha(screen.onAccent, Math.round(255 * activeProgress)));
        canvas.drawCircle(
            tempRect.left + screen.dpF(6.5f), tempRect.centerY(), screen.dpF(2.4f), paint);
        tempRect.set(
            tempRect.left + screen.dpF(12f),
            pillTop + screen.dpF(4f),
            tempRect.right - screen.dpF(6f),
            pillTop + pillH - screen.dpF(4f));
        canvas.drawRoundRect(tempRect, screen.dpF(2f), screen.dpF(2f), paint);
      } else {
        // Tiny top status pill
        tempRect.set(
            centerX - screen.dpF(8f),
            screenRect.top + screen.dpF(11f),
            centerX + screen.dpF(8f),
            screenRect.top + screen.dpF(14.5f));
        paint.setColor(0x55FFFFFF);
        canvas.drawRoundRect(tempRect, screen.dpF(2f), screen.dpF(2f), paint);
      }

      // Stylized Pixel lock screen clock
      clockPaint.setTextSize(screen.dpF(22f));
      clockPaint.setColor(0xEEFFFFFF);
      canvas.drawText("09:30", centerX, screenRect.top + screen.dpF(43f), clockPaint);

      // Schematic notification cards (matching Pixel Settings schematic bars)
      drawNotificationRow(canvas, screenRect.top + screen.dpF(56f), 0.72f);
      drawNotificationRow(canvas, screenRect.top + screen.dpF(74f), 0.54f);

      // 3. Left placeholder lock-screen shortcut (dimmed)
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(0x28FFFFFF);
      canvas.drawCircle(leftShortcutX, shortcutY, screen.dpF(11.5f), paint);
      paint.setColor(0x66FFFFFF);
      canvas.drawCircle(leftShortcutX, shortcutY, screen.dpF(3.5f), paint);

      // 4. Right focal lock-screen shortcut!
      if (pulseProgress > 0f && pulseProgress < 1f) {
        float ringR = btnRadius + screen.dpF(16f) * ease(pulseProgress);
        int alpha = Math.round(130 * (1f - pulseProgress));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(screen.dpF(2f));
        paint.setColor(Screen.withAlpha(0xFFFFFFFF, alpha));
        canvas.drawCircle(rightShortcutX, shortcutY, ringR, paint);
      }

      if (pressProgress > 0.01f) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(screen.dpF(1.8f));
        paint.setColor(Screen.withAlpha(0xFFFFFFFF, Math.round(150 * pressProgress)));
        canvas.drawCircle(
            rightShortcutX,
            shortcutY,
            btnRadius + screen.dpF(4.5f) * pressProgress,
            paint);
      }

      float currentBtnR = btnRadius * (1f + 0.12f * pressProgress);
      int inactiveBg = 0x36FFFFFF;
      int activeBg = 0xFFFFFFFF;
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(Screen.blend(inactiveBg, activeBg, activeProgress));
      canvas.drawCircle(rightShortcutX, shortcutY, currentBtnR, paint);

      if (shortcutIcon != null) {
        int iconHalf = Math.round(screen.dpF(7.5f) * (1f + 0.08f * pressProgress));
        int inactiveTint = 0xEEFFFFFF;
        int activeTint = 0xFF141820;
        shortcutIcon.setTint(Screen.blend(inactiveTint, activeTint, activeProgress));
        shortcutIcon.setBounds(
            Math.round(rightShortcutX) - iconHalf,
            Math.round(shortcutY) - iconHalf,
            Math.round(rightShortcutX) + iconHalf,
            Math.round(shortcutY) + iconHalf);
        shortcutIcon.draw(canvas);
      }

      // 5. One-shot Activity Sheet Launch (matches white schematic app screen in Screenshot!)
      if (sheetProgress > 0.01f) {
        drawLaunchedActivitySheet(canvas, rightShortcutX, shortcutY, sheetProgress);
      }

      canvas.restoreToCount(sc);

      // 6. Touch indicator dot (drawn ABOVE screen clip so it overlaps bezel like Pixel Settings!)
      if (touchAlpha > 0.01f) {
        float touchR = screen.dpF(11.5f) * (0.88f + 0.12f * pressProgress);
        float touchY = shortcutY + screen.dpF(7f) * (1f - pressProgress * 0.4f);
        // Vibrant Pixel blue / dynamic accent touch dot
        int dotColor = Screen.blend(0xFF1B6EF3, screen.accent, 0.35f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Screen.withAlpha(dotColor, Math.round(65 * touchAlpha)));
        canvas.drawCircle(rightShortcutX, touchY, touchR + screen.dpF(4.5f), paint);

        paint.setColor(Screen.withAlpha(dotColor, Math.round(242 * touchAlpha)));
        canvas.drawCircle(rightShortcutX, touchY, touchR, paint);
      }

      canvas.restore();
    }

    private void drawNotificationRow(Canvas canvas, float top, float widthFraction) {
      float padH = screen.dpF(11f);
      float rowH = screen.dpF(13f);
      tempRect.set(screenRect.left + padH, top, screenRect.right - padH, top + rowH);
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(0x22FFFFFF);
      canvas.drawRoundRect(tempRect, rowH / 2f, rowH / 2f, paint);

      paint.setColor(0x75FFFFFF);
      canvas.drawCircle(
          tempRect.left + screen.dpF(6.5f), tempRect.centerY(), screen.dpF(3f), paint);

      float barLeft = tempRect.left + screen.dpF(13f);
      float maxW = tempRect.right - barLeft - screen.dpF(6f);
      tempRect.set(
          barLeft,
          top + screen.dpF(4.5f),
          barLeft + maxW * widthFraction,
          top + rowH - screen.dpF(4.5f));
      paint.setColor(0x66FFFFFF);
      canvas.drawRoundRect(tempRect, screen.dpF(2f), screen.dpF(2f), paint);
    }

    private void drawLaunchedActivitySheet(
        Canvas canvas, float originX, float originY, float progress) {
      float left = originX + (screenRect.left - originX) * progress;
      float top = originY + (screenRect.top - originY) * progress;
      float right = originX + (screenRect.right - originX) * progress;
      float bottom = originY + (screenRect.bottom - originY) * progress;
      float r = screen.dpF(14f) * (1f - 0.2f * progress);

      int alpha = Math.round(255 * clamp01(progress * 1.35f));
      tempRect.set(left, top, right, bottom);
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(Screen.withAlpha(0xFFF8F9FC, alpha));
      canvas.drawRoundRect(tempRect, r, r, paint);

      if (progress > 0.45f) {
        float contentAlpha = clamp01((progress - 0.45f) / 0.55f);
        int headerColor = Screen.withAlpha(0xFFE6E9F0, Math.round(255 * contentAlpha));
        tempRect.set(left, top, right, top + screen.dpF(24f));
        paint.setColor(headerColor);
        canvas.drawRect(tempRect, paint);

        // Schematic app list rows (directly echoing Screenshot_20261204-214633.png!)
        float rowStartTop = top + screen.dpF(34f);
        float[] widths = {0.72f, 0.55f, 0.66f, 0.48f, 0.62f};
        boolean[] tinted = {true, true, false, true, false};
        for (int i = 0; i < widths.length; i++) {
          float ry = rowStartTop + i * screen.dpF(20f);
          if (ry + screen.dpF(12f) > bottom - screen.dpF(10f)) break;
          float cx = left + screen.dpF(15f);
          paint.setColor(
              Screen.withAlpha(
                  tinted[i] ? 0xFFD3E3FD : 0xFFE1E3E8, Math.round(255 * contentAlpha)));
          canvas.drawCircle(cx, ry + screen.dpF(5f), screen.dpF(5f), paint);

          float bl = left + screen.dpF(26f);
          float bw = (right - bl - screen.dpF(14f)) * widths[i];
          tempRect.set(bl, ry + screen.dpF(2f), bl + bw, ry + screen.dpF(8f));
          paint.setColor(Screen.withAlpha(0xFFE8EAEE, Math.round(255 * contentAlpha)));
          canvas.drawRoundRect(tempRect, screen.dpF(3f), screen.dpF(3f), paint);
        }
      }
    }
  }
}
