package com.ypemc.keyguardshortcuts;

import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.*;

public final class EditorActivity extends Screen {
  private Shortcut original;
  private String id, icon;
  private EditText title, start, stop;
  private Switch unlock, toggle;
  private LinearLayout iconRow, stopGroup;
  private TextView startLabel, stateNote;
  private boolean editing;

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
    layout();
    page.setFocusableInTouchMode(true);
    if (original != null && !original.custom()) {
      readOnly();
      return;
    }
    editing = true;
    id =
        original != null ? original.id : (saved != null ? saved.getString("id") : Shortcut.newId());
    icon = original != null ? original.icon : SystemUiIcons.DEFAULT;
    heading(getString(original == null ? R.string.add_shortcut : R.string.edit_shortcut));
    section(R.string.title_label);
    title = field(page, R.string.title_label, original == null ? "" : original.title);
    section(R.string.icon_label);
    iconRow = row();
    styleRow(iconRow);
    addRow(page, iconRow);
    iconRow.setOnClickListener(v -> chooseIcon());
    unlock = switchRow(R.string.unlock_label, original == null || original.unlock);
    note(R.string.unlock_note);
    toggle = switchRow(R.string.two_actions, original != null && original.toggle());
    stateNote = text(getString(R.string.state_hint), 14, muted);
    page.addView(stateNote);
    startLabel = groupHeading(page, R.string.open_action);
    start = target(page, original == null ? "" : original.start);
    stopGroup = column();
    page.addView(stopGroup);
    groupHeading(stopGroup, R.string.off_action);
    stop = target(stopGroup, original == null ? "" : original.stop);
    toggle.setOnCheckedChangeListener((b, checked) -> updateType());
    if (saved != null) {
      icon = saved.getString("icon", icon);
      title.setText(saved.getString("title"));
      start.setText(saved.getString("start"));
      stop.setText(saved.getString("stop"));
      unlock.setChecked(saved.getBoolean("unlock"));
      toggle.setChecked(saved.getBoolean("toggle"));
    }
    updateIcon();
    updateType();
    addRow(page, button(R.string.save, true, this::save));
    if (original != null)
      addRow(
          page,
          button(
              R.string.delete,
              false,
              () ->
                  new AlertDialog.Builder(this)
                      .setMessage(getString(R.string.delete_confirm, original.title))
                      .setNegativeButton(R.string.cancel, null)
                      .setPositiveButton(
                          R.string.delete,
                          (d, w) -> {
                            Catalog.remove(this, original);
                            done();
                          })
                      .show()));
  }

  private void readOnly() {
    Shortcut s = original;
    page.addView(image(s.icon), dp(54), dp(54));
    heading(s.title);
    note(R.string.read_only);
    detail(R.string.unlock_label, getString(s.unlock ? R.string.locked : R.string.not_locked));
    if (s.recorder()) {
      detail(R.string.on_action, getString(R.string.start) + "\nGoogle Recorder · RecordActivity");
      detail(
          R.string.off_action,
          getString(R.string.stop) + "\nGoogle Recorder · RecordRelayActivity");
      detail(R.string.state_source, getString(R.string.rec_source));
    } else {
      Intent intent = s.target(false);
      String destination = intent.getDataString();
      if (destination == null)
        destination =
            intent.getComponent().flattenToShortString()
                + "\nLauncherUI.Shortcut.LaunchType = "
                + s.start;
      detail(R.string.open_action, destination);
    }
    addRow(page, button(R.string.close, false, this::done));
  }

  private void detail(int label, String value) {
    section(label);
    TextView v = text(value, 16, fg);
    v.setTextIsSelectable(true);
    styleRow(v);
    addRow(page, v);
  }

  private void done() {
    setResult(RESULT_OK);
    finish();
  }

  private EditText field(LinearLayout parent, int hint, String value) {
    EditText e = new EditText(this);
    e.setSingleLine(true);
    e.setHint(hint);
    e.setText(value);
    parent.addView(e);
    return e;
  }

  private Switch switchRow(int res, boolean checked) {
    Switch sw = new Switch(this);
    sw.setText(res);
    sw.setChecked(checked);
    styleRow(sw);
    addRow(page, sw);
    return sw;
  }

  private TextView groupHeading(LinearLayout parent, int res) {
    TextView t = text(getString(res), 16, accent);
    t.setPadding(0, dp(14), 0, dp(6));
    parent.addView(t);
    return t;
  }

  private EditText target(LinearLayout parent, String value) {
    EditText e = field(parent, R.string.component_hint, value);
    e.setInputType(
        android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    addRow(
        parent,
        button(R.string.choose_activity, false, () -> new ActivityPicker(this, e::setText).show()));
    return e;
  }

  private void updateIcon() {
    iconRow.removeAllViews();
    iconRow.addView(image(icon), dp(40), dp(40));
    TextView t = text(SystemUiIcons.label(this, icon), 16, fg);
    t.setPadding(dp(12), 0, 0, 0);
    iconRow.addView(t);
  }

  private void chooseIcon() {
    startActivityForResult(
        new Intent(this, IconPickerActivity.class).putExtra("icon", icon), PICK_ICON);
  }

  private static final int PICK_ICON = 1;

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode == PICK_ICON
        && resultCode == RESULT_OK
        && data != null
        && data.getStringExtra("icon") != null) {
      icon = data.getStringExtra("icon");
      updateIcon();
    }
  }

  private void updateType() {
    boolean on = toggle.isChecked();
    stopGroup.setVisibility(on ? View.VISIBLE : View.GONE);
    stateNote.setVisibility(on ? View.VISIBLE : View.GONE);
    startLabel.setText(on ? R.string.on_action : R.string.open_action);
  }

  private String checkedTarget(EditText e) {
    ComponentName component = ComponentName.unflattenFromString(e.getText().toString().trim());
    if (component != null && Shortcut.accessible(this, new Intent().setComponent(component)))
      return component.flattenToShortString();
    e.setError(getString(R.string.bad_target));
    e.requestFocus();
    return null;
  }

  private void save() {
    String name = title.getText().toString().trim();
    if (name.isEmpty()) {
      title.setError(getString(R.string.title_required));
      title.requestFocus();
      return;
    }
    String first = checkedTarget(start);
    if (first == null) return;
    String second = toggle.isChecked() ? checkedTarget(stop) : "";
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
              unlock.isChecked(),
              first,
              second,
              !second.isEmpty() && current != null && current.active));
      done();
    } catch (RuntimeException e) {
      Toast.makeText(this, R.string.save_failed, Toast.LENGTH_SHORT).show();
    }
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    if (!editing) return;
    out.putString("id", id);
    out.putString("icon", icon);
    out.putString("title", title.getText().toString());
    out.putString("start", start.getText().toString());
    out.putString("stop", stop.getText().toString());
    out.putBoolean("unlock", unlock.isChecked());
    out.putBoolean("toggle", toggle.isChecked());
  }
}
