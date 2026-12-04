package com.ypemc.keyguardshortcuts;

import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

public final class EditorActivity extends Screen {
  private static final int PICK_ICON = 1;
  private static final int PICK_START = 2;
  private static final int PICK_STOP = 3;

  private Shortcut original;
  private String id;
  private String icon;
  private String startComponent = "";
  private String stopComponent = "";
  private boolean toggleMode;
  private boolean editing;

  private ShortcutTypeIllustrationView illustration;
  private M3Radio oneShotRadio, toggleRadio;
  private LinearLayout actionsGroup, generalGroup;
  private TargetSlot startSlot, stopSlot;
  private LinearLayout titleCard;
  private EditText titleInput;
  private TextView titleErrorView;
  private LinearLayout iconRow;
  private M3Switch unlockSwitch;

  private String initialTitle = "";
  private String initialIcon = "";
  private String initialStart = "";
  private String initialStop = "";
  private boolean initialUnlock = true;
  private boolean initialToggle = false;

  private boolean backCallbackRegistered;
  private final OnBackInvokedCallback backCallback = this::confirmDiscard;

  @Override
  protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    String requested = getIntent().getStringExtra("id");
    original = Catalog.find(this, requested);
    if (requested != null && original == null) {
      Toast.makeText(this, R.string.not_found, Toast.LENGTH_SHORT).show();
      finish();
      return;
    }

    if (original != null && !original.custom()) {
      buildReadOnlyScreen(original);
      return;
    }

    editing = true;
    id =
        original != null
            ? original.id
            : (saved != null ? saved.getString("id", Shortcut.newId()) : Shortcut.newId());

    initialTitle = original != null ? original.title : "";
    initialIcon = original != null ? original.icon : SystemUiIcons.DEFAULT;
    initialStart = original != null ? original.start : "";
    initialStop = original != null ? original.stop : "";
    initialUnlock = original == null || original.unlock;
    initialToggle = original != null && original.toggle();

    icon = initialIcon;
    startComponent = initialStart;
    stopComponent = initialStop;
    toggleMode = initialToggle;
    String restoredTitle = initialTitle;
    boolean restoredUnlock = initialUnlock;

    if (saved != null) {
      icon = saved.getString("icon", icon);
      restoredTitle = saved.getString("title", restoredTitle);
      startComponent = saved.getString("start", startComponent);
      stopComponent = saved.getString("stop", stopComponent);
      restoredUnlock = saved.getBoolean("unlock", restoredUnlock);
      toggleMode = saved.getBoolean("toggle", toggleMode);
    }

    ImageButton deleteAction = null;
    if (original != null) {
      deleteAction =
          circleIconButton(
              R.drawable.ic_delete_outline,
              getString(R.string.delete),
              card,
              error,
              this::confirmDelete);
    }
    LinearLayout topBar =
        buildTopBar(
            getString(original == null ? R.string.add_shortcut : R.string.edit_shortcut),
            this::handleBackPressed,
            deleteAction);

    LinearLayout bottomBar = column();
    bottomBar.setBackgroundColor(bg);
    Button saveBtn = filledButton(R.string.save, 0, this::save);
    bottomBar.addView(saveBtn, new LinearLayout.LayoutParams(-1, -2));

    scaffold(topBar, bottomBar);
    page.setFocusableInTouchMode(true);

    // 1. Shortcut Type + Pixel Settings Animated Phone Illustration
    illustration = new ShortcutTypeIllustrationView(this, icon, toggleMode);
    page.addView(illustration, new LinearLayout.LayoutParams(-1, -2));

    LinearLayout typeGroup = cardGroup();
    oneShotRadio = new M3Radio(!toggleMode);
    toggleRadio = new M3Radio(toggleMode);
    addGroupItem(
        typeGroup,
        buildTypeRadioCard(
            oneShotRadio, R.string.one_action, R.string.one_action_desc, () -> selectToggle(false)));
    addGroupItem(
        typeGroup,
        buildTypeRadioCard(
            toggleRadio, R.string.two_actions, R.string.state_hint, () -> selectToggle(true)));
    refreshGroupShapes(typeGroup);
    page.addView(typeGroup);

    // 2. Target Actions Group
    sectionHeader(R.string.actions_section);
    actionsGroup = cardGroup();
    startSlot =
        new TargetSlot(
            toggleMode ? R.string.on_action : R.string.open_action,
            PICK_START,
            () -> startComponent,
            val -> {
              startComponent = val;
              startSlot.clearError();
              startSlot.refresh();
              syncDirtyCallback();
            });
    stopSlot =
        new TargetSlot(
            R.string.off_action,
            PICK_STOP,
            () -> stopComponent,
            val -> {
              stopComponent = val;
              stopSlot.clearError();
              stopSlot.refresh();
              syncDirtyCallback();
            });
    addGroupItem(actionsGroup, startSlot.root);
    addGroupItem(actionsGroup, stopSlot.root);
    page.addView(actionsGroup);

    // 3. Appearance & Security Group
    sectionHeader(R.string.general_section);
    generalGroup = cardGroup();
    addGroupItem(generalGroup, buildTitleCard(restoredTitle));
    iconRow = buildIconCard();
    addGroupItem(generalGroup, iconRow);
    addGroupItem(generalGroup, buildUnlockCard(restoredUnlock));
    refreshGroupShapes(generalGroup);
    page.addView(generalGroup);

    updateIconRow();
    applyTypeUi(false);
    syncDirtyCallback();
  }

  private View buildTypeRadioCard(
      M3Radio radio, int titleRes, int descRes, Runnable onSelect) {
    LinearLayout cardRow = row();
    cardRow.setClickable(true);
    cardRow.setFocusable(true);
    cardRow.setGravity(Gravity.CENTER_VERTICAL);
    cardRow.setPadding(dp(18), dp(16), dp(18), dp(16));

    cardRow.addView(radio, dp(24), dp(24));

    LinearLayout texts = column();
    texts.setPadding(dp(16), 0, 0, 0);
    TextView t = mediumText(getString(titleRes), 16f, fg);
    texts.addView(t);
    TextView d = text(getString(descRes), 13.5f, muted);
    d.setLineSpacing(0f, 1.18f);
    d.setPadding(0, dp(4), 0, 0);
    texts.addView(d);
    weight(cardRow, texts);

    cardRow.setAccessibilityDelegate(
        new View.AccessibilityDelegate() {
          @Override
          public void onInitializeAccessibilityNodeInfo(
              View host, android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setClassName(RadioButton.class.getName());
            info.setCheckable(true);
            info.setChecked(radio == toggleRadio ? toggleMode : !toggleMode);
          }
        });
    cardRow.setOnClickListener(v -> onSelect.run());
    return cardRow;
  }

  private void selectToggle(boolean value) {
    if (toggleMode == value) {
      illustration.setToggleMode(value, true);
      return;
    }
    toggleMode = value;
    applyTypeUi(true);
    syncDirtyCallback();
  }

  private void applyTypeUi(boolean animate) {
    oneShotRadio.setRadioSelected(!toggleMode, animate);
    toggleRadio.setRadioSelected(toggleMode, animate);
    illustration.setToggleMode(toggleMode, animate);
    startSlot.setRoleLabel(toggleMode ? R.string.on_action : R.string.open_action);
    stopSlot.root.setVisibility(toggleMode ? View.VISIBLE : View.GONE);
    startSlot.refresh();
    stopSlot.refresh();
    refreshGroupShapes(actionsGroup);
  }

  private View buildTitleCard(String initialValue) {
    titleCard = column();
    titleCard.setClickable(true);
    titleCard.setFocusable(false);
    titleCard.setPadding(dp(18), dp(14), dp(18), dp(14));

    TextView lbl = mediumText(getString(R.string.title_label), 12.5f, accent);
    titleCard.addView(lbl);

    titleInput = new EditText(this);
    titleInput.setBackground(null);
    titleInput.setSingleLine(true);
    titleInput.setHint(R.string.title_placeholder);
    titleInput.setHintTextColor(withAlpha(muted, 0xB0));
    titleInput.setTextColor(fg);
    titleInput.setTextSize(16f);
    titleInput.setPadding(0, dp(6), 0, dp(2));
    titleInput.setText(initialValue);
    titleCard.addView(titleInput, new LinearLayout.LayoutParams(-1, -2));

    titleErrorView = text("", 12.5f, error);
    titleErrorView.setPadding(0, dp(4), 0, 0);
    titleErrorView.setVisibility(View.GONE);
    titleCard.addView(titleErrorView);

    titleInput.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            if (!s.toString().trim().isEmpty()) clearTitleError();
            syncDirtyCallback();
          }
        });

    titleCard.setOnClickListener(
        v -> {
          titleInput.requestFocus();
          titleInput.setSelection(titleInput.getText().length());
          InputMethodManager imm = getSystemService(InputMethodManager.class);
          if (imm != null) imm.showSoftInput(titleInput, InputMethodManager.SHOW_IMPLICIT);
        });
    return titleCard;
  }

  private void showTitleError() {
    titleCard.setTag(R.id.tag_card_error, Boolean.TRUE);
    titleErrorView.setText(R.string.title_required);
    titleErrorView.setVisibility(View.VISIBLE);
    refreshGroupShapes(generalGroup);
    titleInput.requestFocus();
    scrollView.smoothScrollTo(0, generalGroup.getTop());
  }

  private void clearTitleError() {
    if (Boolean.TRUE.equals(titleCard.getTag(R.id.tag_card_error))) {
      titleCard.setTag(R.id.tag_card_error, null);
      titleErrorView.setVisibility(View.GONE);
      refreshGroupShapes(generalGroup);
    }
  }

  private LinearLayout buildIconCard() {
    LinearLayout r = row();
    r.setClickable(true);
    r.setFocusable(true);
    r.setMinimumHeight(dp(72));
    r.setPadding(dp(16), dp(14), dp(16), dp(14));
    r.setOnClickListener(v -> chooseIcon());
    return r;
  }

  private void updateIconRow() {
    iconRow.removeAllViews();
    iconRow.addView(shortcutBadge(icon, true), dp(44), dp(44));

    LinearLayout labels = column();
    labels.setPadding(dp(16), 0, dp(12), 0);
    labels.addView(mediumText(getString(R.string.icon_label), 16f, fg));

    String friendly = SystemUiIcons.label(this, icon);
    TextView sub = text(friendly, 13.5f, muted);
    sub.setSingleLine(true);
    sub.setEllipsize(TextUtils.TruncateAt.END);
    sub.setPadding(0, dp(2), 0, 0);
    labels.addView(sub);

    weight(iconRow, labels);
    iconRow.addView(chevronView(), dp(24), dp(24));

    if (illustration != null) illustration.setIconName(icon);
  }

  private View buildUnlockCard(boolean checked) {
    LinearLayout r = row();
    r.setClickable(true);
    r.setFocusable(true);
    r.setMinimumHeight(dp(76));
    r.setPadding(dp(18), dp(16), dp(18), dp(16));

    LinearLayout labels = column();
    labels.setPadding(0, 0, dp(16), 0);
    labels.addView(mediumText(getString(R.string.unlock_label), 16f, fg));
    TextView sub = text(getString(R.string.unlock_note), 13.5f, muted);
    sub.setLineSpacing(0f, 1.15f);
    sub.setPadding(0, dp(3), 0, 0);
    labels.addView(sub);
    weight(r, labels);

    unlockSwitch = new M3Switch(checked);
    unlockSwitch.setClickable(false);
    unlockSwitch.setFocusable(false);
    unlockSwitch.setOnCheckedChanged(val -> syncDirtyCallback());
    r.addView(unlockSwitch);

    r.setOnClickListener(v -> unlockSwitch.toggle());
    return r;
  }

  /**
   * Rich Target Action card with split action:
   * - Main tap opens visual ActivityPickerActivity
   * - Trailing code button opens manual package/.Activity input dialog
   */
  private final class TargetSlot {
    final LinearLayout root;
    private final TextView overline;
    private final FrameLayout iconFrame;
    private final TextView primaryText;
    private final TextView secondaryText;
    private final java.util.function.Supplier<String> getter;
    private final java.util.function.Consumer<String> setter;
    private boolean hasError;

    TargetSlot(
        int roleLabelRes,
        int requestCode,
        java.util.function.Supplier<String> getter,
        java.util.function.Consumer<String> setter) {
      this.getter = getter;
      this.setter = setter;

      root = row();
      root.setClickable(true);
      root.setFocusable(true);
      root.setMinimumHeight(dp(80));
      root.setPadding(dp(16), dp(14), dp(12), dp(14));

      iconFrame = new FrameLayout(EditorActivity.this);
      root.addView(iconFrame, dp(44), dp(44));

      LinearLayout textCol = column();
      textCol.setPadding(dp(14), 0, dp(8), 0);

      overline = mediumText(getString(roleLabelRes), 12f, accent);
      textCol.addView(overline);

      primaryText = mediumText("", 15.5f, fg);
      primaryText.setSingleLine(true);
      primaryText.setEllipsize(TextUtils.TruncateAt.END);
      primaryText.setPadding(0, dp(2), 0, 0);
      textCol.addView(primaryText);

      secondaryText = text("", 12.5f, muted);
      secondaryText.setTypeface(Typeface.MONOSPACE);
      secondaryText.setSingleLine(true);
      secondaryText.setEllipsize(TextUtils.TruncateAt.MIDDLE);
      secondaryText.setPadding(0, dp(2), 0, 0);
      textCol.addView(secondaryText);

      weight(root, textCol);

      root.addView(chevronView(), dp(22), dp(22));

      // Vertical divider + manual component button (matching Pixel Settings split card style!)
      View divider = new View(EditorActivity.this);
      divider.setBackgroundColor(outlineVariant);
      LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1), dp(28));
      divLp.setMargins(dp(8), 0, dp(6), 0);
      root.addView(divider, divLp);

      ImageButton manualBtn =
          circleIconButton(
              R.drawable.ic_code,
              getString(R.string.manual_component),
              android.graphics.Color.TRANSPARENT,
              muted,
              this::showManualInputDialog);
      root.addView(manualBtn, dp(40), dp(40));

      root.setOnClickListener(
          v ->
              startActivityForResult(
                  new Intent(EditorActivity.this, ActivityPickerActivity.class)
                      .putExtra("current", getter.get()),
                  requestCode));
    }

    void setRoleLabel(int resId) {
      overline.setText(resId);
    }

    void showError() {
      hasError = true;
      root.setTag(R.id.tag_card_error, Boolean.TRUE);
      refresh();
      refreshGroupShapes(actionsGroup);
      scrollView.smoothScrollTo(0, actionsGroup.getTop());
    }

    void clearError() {
      if (hasError) {
        hasError = false;
        root.setTag(R.id.tag_card_error, null);
        refreshGroupShapes(actionsGroup);
      }
    }

    void refresh() {
      iconFrame.removeAllViews();
      String raw = getter.get() == null ? "" : getter.get().trim();
      if (raw.isEmpty()) {
        ImageView addIcon = new ImageView(EditorActivity.this);
        addIcon.setImageResource(R.drawable.ic_add);
        addIcon.setImageTintList(ColorStateList.valueOf(hasError ? onErrorContainer : muted));
        addIcon.setBackground(shape(hasError ? errorContainer : cardHighest, 14f));
        addIcon.setPadding(dp(10), dp(10), dp(10), dp(10));
        iconFrame.addView(addIcon, new FrameLayout.LayoutParams(-1, -1));

        primaryText.setText(R.string.tap_to_choose_activity);
        primaryText.setTextColor(hasError ? error : muted);
        if (hasError) {
          secondaryText.setTypeface(Typeface.DEFAULT);
          secondaryText.setText(R.string.bad_target);
          secondaryText.setTextColor(error);
          secondaryText.setVisibility(View.VISIBLE);
        } else {
          secondaryText.setVisibility(View.GONE);
        }
        return;
      }

      ComponentName cn = ComponentName.unflattenFromString(raw);
      PackageManager pm = getPackageManager();
      boolean ok = cn != null && Shortcut.accessible(EditorActivity.this, new Intent().setComponent(cn));

      if (ok) {
        try {
          ActivityInfo ai = pm.getActivityInfo(cn, 0);
          Drawable appIcon = ai.applicationInfo.loadIcon(pm);
          ImageView iv = new ImageView(EditorActivity.this);
          iv.setImageDrawable(appIcon);
          iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
          iconFrame.addView(iv, new FrameLayout.LayoutParams(-1, -1));

          String appLabel = ai.applicationInfo.loadLabel(pm).toString();
          String shortCls = shortClassName(cn);
          primaryText.setText(getString(R.string.target_summary, appLabel, shortCls));
          primaryText.setTextColor(fg);
          secondaryText.setTypeface(Typeface.MONOSPACE);
          secondaryText.setText(cn.flattenToShortString());
          secondaryText.setTextColor(muted);
          secondaryText.setVisibility(View.VISIBLE);
          return;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
      }

      // Unreachable or invalid manual component
      ImageView broken = new ImageView(EditorActivity.this);
      broken.setImageResource(R.drawable.ic_broken_image);
      broken.setImageTintList(ColorStateList.valueOf(onErrorContainer));
      broken.setBackground(shape(errorContainer, 14f));
      broken.setPadding(dp(10), dp(10), dp(10), dp(10));
      iconFrame.addView(broken, new FrameLayout.LayoutParams(-1, -1));

      primaryText.setText(raw);
      primaryText.setTextColor(fg);
      secondaryText.setTypeface(Typeface.DEFAULT);
      secondaryText.setText(R.string.bad_target);
      secondaryText.setTextColor(error);
      secondaryText.setVisibility(View.VISIBLE);
    }

    private void showManualInputDialog() {
      LinearLayout wrap = column();
      wrap.setPadding(dp(24), dp(16), dp(24), dp(4));

      EditText input = new EditText(EditorActivity.this);
      input.setSingleLine(true);
      input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
      input.setTypeface(Typeface.MONOSPACE);
      input.setTextSize(14.5f);
      input.setTextColor(fg);
      input.setHintTextColor(muted);
      input.setHint(R.string.component_hint);
      input.setText(getter.get());
      input.setPadding(dp(14), dp(14), dp(14), dp(14));
      input.setBackground(shape(cardHighest, 14f));
      wrap.addView(input, new LinearLayout.LayoutParams(-1, -2));

      TextView errText = text(getString(R.string.bad_target), 12.5f, error);
      errText.setPadding(dp(4), dp(8), dp(4), 0);
      errText.setVisibility(View.GONE);
      wrap.addView(errText);

      AlertDialog dialog =
          new AlertDialog.Builder(EditorActivity.this)
              .setTitle(R.string.manual_component)
              .setView(wrap)
              .setNegativeButton(R.string.cancel, null)
              .setPositiveButton(R.string.close, null)
              .create();
      dialog.show();
      styleDialog(dialog);

      dialog
          .getButton(AlertDialog.BUTTON_POSITIVE)
          .setOnClickListener(
              v -> {
                String candidate = input.getText().toString().trim();
                ComponentName cn = ComponentName.unflattenFromString(candidate);
                if (cn != null
                    && Shortcut.accessible(EditorActivity.this, new Intent().setComponent(cn))) {
                  String normalized = cn.flattenToShortString();
                  setter.accept(normalized);
                  maybeAutoFillTitle(cn);
                  dialog.dismiss();
                } else {
                  errText.setVisibility(View.VISIBLE);
                }
              });
    }
  }

  static String shortClassName(ComponentName cn) {
    String cls = cn.getClassName();
    int dot = cls.lastIndexOf('.');
    return dot >= 0 && dot + 1 < cls.length() ? cls.substring(dot + 1) : cls;
  }

  private void maybeAutoFillTitle(ComponentName cn) {
    if (titleInput == null || !titleInput.getText().toString().trim().isEmpty()) return;
    try {
      PackageManager pm = getPackageManager();
      ActivityInfo ai = pm.getActivityInfo(cn, 0);
      CharSequence label = ai.loadLabel(pm);
      if (label == null || label.toString().trim().isEmpty()) {
        label = ai.applicationInfo.loadLabel(pm);
      }
      if (label != null && !label.toString().trim().isEmpty()) {
        titleInput.setText(label.toString().trim());
      }
    } catch (PackageManager.NameNotFoundException ignored) {
    }
  }

  private void buildReadOnlyScreen(Shortcut s) {
    LinearLayout topBar = buildTopBar(s.title, this::done, null);
    scaffold(topBar, null);

    // Animated illustration also works for built-in shortcuts (Recorder = toggle, others = oneshot)
    ShortcutTypeIllustrationView preview =
        new ShortcutTypeIllustrationView(this, s.icon, s.toggle());
    page.addView(preview, new LinearLayout.LayoutParams(-1, -2));

    // Status chips row
    LinearLayout badges = row();
    badges.setGravity(Gravity.CENTER);
    badges.setPadding(0, 0, 0, dp(16));
    badges.addView(buildBadgePill(getString(R.string.read_only), secondaryContainer, onSecondaryContainer));

    boolean ready = s.available(this);
    View spacer = new View(this);
    badges.addView(spacer, dp(8), dp(1));
    badges.addView(
        buildBadgePill(
            getString(ready ? R.string.status_ready : R.string.not_installed),
            ready ? tint : errorContainer,
            ready ? onTint : onErrorContainer));
    page.addView(badges);

    LinearLayout infoGroup = cardGroup();
    addGroupItem(
        infoGroup,
        buildDetailCard(
            R.string.kind,
            getString(s.toggle() ? R.string.two_actions : R.string.one_action),
            false));
    addGroupItem(
        infoGroup,
        buildDetailCard(
            R.string.unlock_label,
            getString(s.unlock ? R.string.locked : R.string.not_locked),
            false));

    if (s.recorder()) {
      addGroupItem(
          infoGroup,
          buildDetailCard(
              R.string.on_action,
              getString(R.string.start) + "\nGoogle Recorder · RecordActivity",
              true));
      addGroupItem(
          infoGroup,
          buildDetailCard(
              R.string.off_action,
              getString(R.string.stop) + "\nGoogle Recorder · RecordRelayActivity",
              true));
      addGroupItem(infoGroup, buildDetailCard(R.string.state_source, getString(R.string.rec_source), false));
    } else {
      Intent intent = s.target(false);
      String destination = intent.getDataString();
      if (destination == null && intent.getComponent() != null) {
        destination =
            intent.getComponent().flattenToShortString()
                + "\nLauncherUI.Shortcut.LaunchType = "
                + s.start;
      }
      addGroupItem(infoGroup, buildDetailCard(R.string.open_action, destination, true));
    }
    refreshGroupShapes(infoGroup);
    page.addView(infoGroup);
  }

  private TextView buildBadgePill(String label, int bgFill, int textColor) {
    TextView chip = mediumText(label, 12.5f, textColor);
    chip.setBackground(shape(bgFill, 16f));
    chip.setPadding(dp(12), dp(6), dp(12), dp(6));
    return chip;
  }

  private View buildDetailCard(int labelRes, String value, boolean monospaceSecondary) {
    LinearLayout c = column();
    c.setPadding(dp(18), dp(15), dp(18), dp(15));
    c.addView(mediumText(getString(labelRes), 12.5f, accent));
    TextView v = text(value, monospaceSecondary ? 14f : 15.5f, fg);
    if (monospaceSecondary) v.setTypeface(Typeface.MONOSPACE);
    v.setLineSpacing(0f, 1.2f);
    v.setTextIsSelectable(true);
    v.setPadding(0, dp(4), 0, 0);
    c.addView(v);
    return c;
  }

  private void chooseIcon() {
    startActivityForResult(
        new Intent(this, IconPickerActivity.class).putExtra("icon", icon), PICK_ICON);
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (resultCode != RESULT_OK || data == null) return;
    if (requestCode == PICK_ICON) {
      String picked = data.getStringExtra("icon");
      if (picked != null) {
        icon = picked;
        updateIconRow();
        syncDirtyCallback();
      }
    } else if (requestCode == PICK_START || requestCode == PICK_STOP) {
      String comp = data.getStringExtra("component");
      if (comp != null) {
        ComponentName cn = ComponentName.unflattenFromString(comp);
        if (requestCode == PICK_START) {
          startComponent = comp;
          startSlot.clearError();
          startSlot.refresh();
          if (cn != null) maybeAutoFillTitle(cn);
        } else {
          stopComponent = comp;
          stopSlot.clearError();
          stopSlot.refresh();
        }
        syncDirtyCallback();
      }
    }
  }

  private String validateComponent(String raw, TargetSlot slot) {
    ComponentName component = ComponentName.unflattenFromString(raw == null ? "" : raw.trim());
    if (component != null && Shortcut.accessible(this, new Intent().setComponent(component))) {
      return component.flattenToShortString();
    }
    slot.showError();
    return null;
  }

  private void save() {
    String name = titleInput.getText().toString().trim();
    if (name.isEmpty()) {
      showTitleError();
      return;
    }
    String first = validateComponent(startComponent, startSlot);
    if (first == null) return;
    String second = toggleMode ? validateComponent(stopComponent, stopSlot) : "";
    if (second == null) return;

    Shortcut current = Catalog.find(this, id);
    if (original != null && current == null) {
      Toast.makeText(this, R.string.not_found, Toast.LENGTH_SHORT).show();
      finish();
      return;
    }
    try {
      Catalog.save(
          this,
          new Shortcut(
              id,
              name,
              icon,
              unlockSwitch.isChecked(),
              first,
              second,
              !second.isEmpty() && current != null && current.active));
      unregisterDirtyCallback();
      done();
    } catch (RuntimeException e) {
      Toast.makeText(this, R.string.save_failed, Toast.LENGTH_SHORT).show();
    }
  }

  private void confirmDelete() {
    if (original == null) return;
    AlertDialog dialog =
        new AlertDialog.Builder(this)
            .setTitle(R.string.delete)
            .setMessage(getString(R.string.delete_confirm, original.title))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(
                R.string.delete,
                (d, w) -> {
                  Catalog.remove(this, original);
                  unregisterDirtyCallback();
                  done();
                })
            .show();
    styleDialog(dialog);
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(error);
  }

  private boolean hasUnsavedChanges() {
    if (!editing || titleInput == null || unlockSwitch == null) return false;
    String curTitle = titleInput.getText().toString().trim();
    String curStop = toggleMode ? stopComponent : "";
    String origStop = initialToggle ? initialStop : "";
    return !curTitle.equals(initialTitle)
        || !icon.equals(initialIcon)
        || !startComponent.equals(initialStart)
        || !curStop.equals(origStop)
        || unlockSwitch.isChecked() != initialUnlock
        || toggleMode != initialToggle;
  }

  private void syncDirtyCallback() {
    boolean dirty = hasUnsavedChanges();
    if (dirty && !backCallbackRegistered) {
      getOnBackInvokedDispatcher()
          .registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
      backCallbackRegistered = true;
    } else if (!dirty && backCallbackRegistered) {
      unregisterDirtyCallback();
    }
  }

  private void unregisterDirtyCallback() {
    if (backCallbackRegistered) {
      getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
      backCallbackRegistered = false;
    }
  }

  private void handleBackPressed() {
    if (hasUnsavedChanges()) confirmDiscard();
    else finish();
  }

  private void confirmDiscard() {
    AlertDialog dialog =
        new AlertDialog.Builder(this)
            .setTitle(R.string.discard_title)
            .setMessage(R.string.discard_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(
                R.string.discard,
                (d, w) -> {
                  unregisterDirtyCallback();
                  finish();
                })
            .show();
    styleDialog(dialog);
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(error);
  }

  private void done() {
    setResult(RESULT_OK);
    finish();
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    if (!editing) return;
    out.putString("id", id);
    out.putString("icon", icon);
    out.putString("title", titleInput.getText().toString());
    out.putString("start", startComponent);
    out.putString("stop", stopComponent);
    out.putBoolean("unlock", unlockSwitch.isChecked());
    out.putBoolean("toggle", toggleMode);
  }

  @Override
  protected void onDestroy() {
    unregisterDirtyCallback();
    super.onDestroy();
  }
}
