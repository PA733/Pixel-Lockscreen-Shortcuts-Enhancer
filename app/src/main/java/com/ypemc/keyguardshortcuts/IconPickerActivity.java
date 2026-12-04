package com.ypemc.keyguardshortcuts;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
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
  private SearchView search;
  private GridView grid;
  private TextView status;

  @Override
  protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    selected = getIntent().getStringExtra("icon");
    LinearLayout root = column();
    root.setFocusableInTouchMode(true);
    LinearLayout bar = row();
    bar.setPadding(dp(12), dp(8), dp(16), dp(12));
    ImageButton back = new ImageButton(this);
    TypedValue arrow = new TypedValue();
    getTheme().resolveAttribute(android.R.attr.homeAsUpIndicator, arrow, true);
    back.setImageResource(arrow.resourceId);
    back.setBackgroundColor(android.graphics.Color.TRANSPARENT);
    back.setContentDescription(getString(R.string.back));
    back.setOnClickListener(v -> finish());
    bar.addView(back, dp(48), dp(48));
    search = new SearchView(this);
    search.setIconifiedByDefault(false);
    search.setBackground(shape(card, 24));
    search.setQueryHint(getString(R.string.search_icons));
    weight(bar, search);
    root.addView(bar);
    status = text(getString(R.string.loading_icons), 16, muted);
    status.setGravity(Gravity.CENTER);
    root.addView(status, -1, dp(80));
    grid = new GridView(this);
    grid.setNumColumns(Math.max(3, getResources().getConfiguration().screenWidthDp / 116));
    grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    grid.setPadding(dp(12), 0, dp(12), dp(8));
    grid.setVerticalSpacing(dp(6));
    grid.setClipToPadding(false);
    grid.setAdapter(adapter);
    grid.setOnItemClickListener(
        (p, v, pos, id) -> {
          SystemUiIcons.Icon icon = matches.get(pos);
          // Some valid drawables cannot be rasterized on a software canvas. A missing
          // thumbnail should not prevent selecting a resource Android can inflate.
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
    root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
    showContent(root);
    if (saved != null) search.setQuery(saved.getString("query"), false);
    search.setOnQueryTextListener(
        new SearchView.OnQueryTextListener() {
          @Override
          public boolean onQueryTextSubmit(String q) {
            search.clearFocus();
            return true;
          }

          @Override
          public boolean onQueryTextChange(String q) {
            if (!all.isEmpty()) {
              filter(q);
              grid.setSelection(0);
            }
            return true;
          }
        });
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
                  filter(search.getQuery().toString());
                  if (saved != null)
                    grid.setSelectionFromTop(saved.getInt("first"), saved.getInt("offset"));
                });
          } catch (IOException | RuntimeException e) {
            Log.w("KeyguardShortcuts", "Could not list SystemUI drawables", e);
            runOnUiThread(() -> status.setText(R.string.icons_load_failed));
          }
        });
  }

  private void filter(String query) {
    String[] words = query.trim().toLowerCase(Locale.ROOT).split("\\s+");
    ArrayList<SystemUiIcons.Icon> filtered = new ArrayList<>();
    outer:
    for (SystemUiIcons.Icon icon : all) {
      for (String word : words) if (!icon.searchable().contains(word)) continue outer;
      filtered.add(icon);
    }
    matches = filtered;
    adapter.notifyDataSetChanged();
    status.setText(R.string.no_icons);
    status.setVisibility(matches.isEmpty() ? View.VISIBLE : View.GONE);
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
      setPadding(dp(3), dp(6), dp(3), dp(2));
      preview = new ImageView(IconPickerActivity.this);
      preview.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
      addView(preview, dp(56), dp(56));
      caption = text("", 12, fg);
      caption.setPadding(0, dp(4), 0, 0);
      caption.setGravity(Gravity.CENTER);
      caption.setMaxLines(2);
      caption.setMinLines(2);
      caption.setEllipsize(TextUtils.TruncateAt.END);
      addView(caption, -1, -2);
    }
  }

  private final class IconAdapter extends BaseAdapter {
    public int getCount() {
      return matches.size();
    }

    public SystemUiIcons.Icon getItem(int pos) {
      return matches.get(pos);
    }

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
      GradientDrawable circle = shape(tint, 28);
      if (icon.name().equals(selected)) circle.setStroke(dp(2), accent);
      cell.preview.setBackground(circle);
      Bitmap cached = previews.get(icon.id());
      cell.preview.setImageDrawable(null);
      if (cached != null) cell.preview.setImageBitmap(cached);
      else if (failedPreviews.contains(icon.id()))
        cell.preview.setImageResource(android.R.drawable.ic_delete);
      else cell.pending = worker.submit(() -> loadPreview(icon, cell));
      return cell;
    }
  }

  // Rasterize visible cells at lock-screen icon size; never start drawable animations in the grid.
  private void loadPreview(SystemUiIcons.Icon icon, Cell cell) {
    Bitmap bitmap;
    try {
      Drawable drawable = host.getDrawable(icon.id()).mutate();
      int size = dp(32);
      bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
      drawable.setTint(accent);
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
            if (cell.resource == icon.id())
              cell.preview.setImageResource(android.R.drawable.ic_delete);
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
    state.putString("query", search.getQuery().toString());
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
