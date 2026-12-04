package com.ypemc.keyguardshortcuts;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class IconPickerActivity extends Screen {
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final LruCache<Integer, Bitmap> previews =
      new LruCache<>(4 * 1024 * 1024) {
        @Override
        protected int sizeOf(Integer key, Bitmap value) {
          return value.getByteCount();
        }
      };
  private final Set<Integer> failedPreviews = new HashSet<>();
  private final IconAdapter adapter = new IconAdapter();
  private List<SystemUiIcons.Icon> all = List.of(), matches = List.of();
  private String selected;
  private EditText searchInput;
  private GridView grid;
  private LinearLayout statusBox;
  private ProgressBar spinner;
  private TextView statusText;

  @Override
  protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    setTitle(R.string.edit_icon);
    selected = getIntent().getStringExtra("icon");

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
            R.string.search_icons,
            q -> {
              if (!all.isEmpty()) {
                filter(q);
                grid.setSelection(0);
              }
            });
    root.addView(bar);

    FrameLayout body = new FrameLayout(this);

    grid = new GridView(this);
    grid.setNumColumns(Math.max(3, getResources().getConfiguration().screenWidthDp / 96));
    grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    grid.setPadding(dp(16), dp(4), dp(16), dp(24));
    grid.setHorizontalSpacing(dp(8));
    grid.setVerticalSpacing(dp(8));
    grid.setClipToPadding(false);
    grid.setSelector(android.R.color.transparent);
    grid.setVerticalScrollBarEnabled(false);
    grid.setAdapter(adapter);
    grid.setOnItemClickListener(
        (p, v, pos, id) -> {
          SystemUiIcons.Icon icon = matches.get(pos);
          if (((Cell) v).preview.getDrawable() == null || failedPreviews.contains(icon.id())) {
            try {
              host.getDrawable(icon.id());
            } catch (RuntimeException unavailable) {
              Toast.makeText(this, R.string.unavailable_icon, Toast.LENGTH_SHORT).show();
              return;
            }
          }
          setResult(RESULT_OK, new Intent().putExtra("icon", icon.name()));
          finish();
        });
    body.addView(grid, new FrameLayout.LayoutParams(-1, -1));

    statusBox = column();
    statusBox.setGravity(Gravity.CENTER);
    statusBox.setPadding(dp(32), dp(32), dp(32), dp(32));
    spinner = new ProgressBar(this);
    spinner.setIndeterminateTintList(ColorStateList.valueOf(accent));
    statusBox.addView(spinner, dp(36), dp(36));
    statusText = text(getString(R.string.loading_icons), 15f, muted);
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
          grid.setPadding(
              bars.left + dp(16), dp(4), bars.right + dp(16), bars.bottom + dp(24));
          return insets;
        });
    setContentView(root);

    if (saved != null) {
      String q = saved.getString("query", "");
      if (!q.isEmpty()) searchInput.setText(q);
    }

    worker.execute(
        () -> {
          try {
            if (host == null) throw new IOException("SystemUI resources unavailable");
            List<SystemUiIcons.Icon> found = SystemUiIcons.load(this, host, selected);
            Log.d("KeyguardShortcuts", "Indexed SystemUI drawables: " + found.size());
            runOnUiThread(
                () -> {
                  if (isDestroyed() || isFinishing()) return;
                  all = found;
                  spinner.setVisibility(View.GONE);
                  filter(searchInput.getText().toString());
                  if (saved != null)
                    grid.setSelectionFromTop(saved.getInt("first"), saved.getInt("offset"));
                });
          } catch (IOException | RuntimeException e) {
            Log.w("KeyguardShortcuts", "Could not list SystemUI drawables", e);
            runOnUiThread(
                () -> {
                  spinner.setVisibility(View.GONE);
                  statusText.setText(R.string.icons_load_failed);
                  statusBox.setVisibility(View.VISIBLE);
                });
          }
        });
  }

  private void filter(String query) {
    String trimmed = query.trim().toLowerCase(Locale.ROOT);
    String[] words = trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");
    ArrayList<SystemUiIcons.Icon> filtered = new ArrayList<>();
    outer:
    for (SystemUiIcons.Icon icon : all) {
      for (String word : words) if (!icon.searchable().contains(word)) continue outer;
      filtered.add(icon);
    }
    matches = filtered;
    adapter.notifyDataSetChanged();
    statusText.setText(R.string.no_icons);
    statusBox.setVisibility(matches.isEmpty() ? View.VISIBLE : View.GONE);
  }

  private final class Cell extends LinearLayout {
    final ImageView preview;
    final TextView caption;
    int resource;
    Future<?> pending;

    Cell() {
      super(IconPickerActivity.this);
      setOrientation(VERTICAL);
      setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
      setPadding(dp(8), dp(12), dp(8), dp(10));

      preview = new ImageView(IconPickerActivity.this);
      preview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
      preview.setPadding(dp(10), dp(10), dp(10), dp(10));
      addView(preview, dp(52), dp(52));

      caption = text("", 11.5f, muted);
      caption.setPadding(0, dp(8), 0, 0);
      caption.setGravity(Gravity.CENTER);
      caption.setMaxLines(2);
      caption.setMinLines(2);
      caption.setEllipsize(TextUtils.TruncateAt.END);
      addView(caption, -1, -2);
    }
  }

  private final class IconAdapter extends BaseAdapter {
    @Override
    public int getCount() {
      return matches.size();
    }

    @Override
    public SystemUiIcons.Icon getItem(int pos) {
      return matches.get(pos);
    }

    @Override
    public long getItemId(int pos) {
      return getItem(pos).id();
    }

    @Override
    public View getView(int pos, View old, ViewGroup parent) {
      Cell cell = old == null ? new Cell() : (Cell) old;
      SystemUiIcons.Icon icon = getItem(pos);
      if (cell.pending != null) cell.pending.cancel(false);
      cell.resource = icon.id();
      cell.caption.setText(icon.label());
      cell.setContentDescription(icon.name());

      boolean isSelected = icon.name().equals(selected);
      GradientDrawable tileBg = shape(isSelected ? tint : card, 20f);
      if (isSelected) tileBg.setStroke(dp(1.5f), accent);
      cell.setBackground(rippleBg(tileBg));

      cell.preview.setBackground(shape(isSelected ? accent : cardHigh, 26f));
      int iconTint = isSelected ? onAccent : fg;
      cell.preview.setImageTintList(ColorStateList.valueOf(iconTint));
      cell.caption.setTextColor(isSelected ? onTint : muted);

      Bitmap cached = previews.get(icon.id());
      cell.preview.setImageDrawable(null);
      if (cached != null) {
        cell.preview.setImageBitmap(cached);
      } else if (failedPreviews.contains(icon.id())) {
        cell.preview.setImageResource(R.drawable.ic_broken_image);
        cell.preview.setImageTintList(ColorStateList.valueOf(muted));
      } else {
        cell.pending = worker.submit(() -> loadPreview(icon, cell));
      }
      return cell;
    }
  }

  // Rasterize visible cells in white so ImageView tint handles selected/unselected states cleanly.
  private void loadPreview(SystemUiIcons.Icon icon, Cell cell) {
    Bitmap bitmap;
    try {
      Drawable drawable = host.getDrawable(icon.id()).mutate();
      int size = dp(32);
      bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
      drawable.setTint(Color.WHITE);
      int width = drawable.getIntrinsicWidth(), height = drawable.getIntrinsicHeight();
      int w = size, h = size;
      if (width > 0 && height > 0) {
        float scale = (float) size / Math.max(width, height);
        w = Math.max(1, Math.round(width * scale));
        h = Math.max(1, Math.round(height * scale));
      }
      int x = (size - w) / 2, y = (size - h) / 2;
      drawable.setBounds(x, y, x + w, y + h);
      drawable.draw(new Canvas(bitmap));
    } catch (RuntimeException e) {
      runOnUiThread(
          () -> {
            if (isDestroyed()) return;
            failedPreviews.add(icon.id());
            if (cell.resource == icon.id()) {
              cell.preview.setImageResource(R.drawable.ic_broken_image);
              cell.preview.setImageTintList(ColorStateList.valueOf(muted));
            }
          });
      return;
    }
    previews.put(icon.id(), bitmap);
    runOnUiThread(
        () -> {
          if (!isDestroyed() && cell.resource == icon.id()) cell.preview.setImageBitmap(bitmap);
        });
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    super.onSaveInstanceState(state);
    state.putString("query", searchInput.getText().toString());
    state.putInt("first", grid.getFirstVisiblePosition());
    if (grid.getChildCount() > 0)
      state.putInt("offset", grid.getChildAt(0).getTop() - grid.getPaddingTop());
  }

  @Override
  protected void onDestroy() {
    worker.shutdownNow();
    super.onDestroy();
  }
}
