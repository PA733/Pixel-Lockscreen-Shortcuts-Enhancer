package com.ypemc.keyguardshortcuts;

import android.content.Intent;
import android.widget.*;
import java.util.List;

public final class MainActivity extends Screen {
  @Override
  protected void onResume() {
    super.onResume();
    layout();
    heading(getString(R.string.app_name));
    note(R.string.place_hint);
    section(R.string.custom_shortcuts);
    shortcuts(Catalog.custom(this));
    addRow(page, button(R.string.add_shortcut, true, () -> open(null)));
    section(R.string.built_in);
    shortcuts(Shortcut.builtins(this));
  }

  private void shortcuts(List<Shortcut> items) {
    for (Shortcut s : items) {
      LinearLayout r = row();
      styleRow(r);
      r.addView(image(s.icon), dp(44), dp(44));
      TextView label = text(s.title, 17, fg);
      label.setPadding(dp(14), 0, 0, 0);
      weight(r, label);
      TextView chevron = text("›", 25, muted);
      chevron.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      r.addView(chevron);
      r.setOnClickListener(v -> open(s.id));
      addRow(page, r);
    }
  }

  private void open(String id) {
    startActivity(new Intent(this, EditorActivity.class).putExtra("id", id));
  }
}
