package com.ypemc.keyguardshortcuts;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.util.Log;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.json.JSONException;

/**
 * One preferences file per Android user. The exported endpoint is read-only and
 * permission-protected.
 */
public final class Catalog extends ContentProvider {
  static final Uri URI = Uri.parse("content://" + Shortcut.APP + ".catalog/shortcuts");

  private static SharedPreferences prefs(Context c) {
    return c.createDeviceProtectedStorageContext()
        .getSharedPreferences("shortcuts", Context.MODE_PRIVATE);
  }

  static List<Shortcut> custom(Context c) {
    List<Shortcut> rows = new ArrayList<>();
    for (Object value : prefs(c).getAll().values()) {
      try {
        rows.add(Shortcut.parse((String) value));
      } catch (JSONException | ClassCastException e) {
        Log.w("KeyguardShortcuts", "Invalid shortcut", e);
      }
    }
    rows.sort(Comparator.comparing(s -> s.title, String.CASE_INSENSITIVE_ORDER));
    return rows;
  }

  static Shortcut find(Context c, String id) {
    for (Shortcut s : Shortcut.builtins(c)) if (s.id.equals(id)) return s;
    if (id == null || !id.startsWith("custom_")) return null;
    String raw = prefs(c).getString(id, null);
    try {
      return raw == null ? null : Shortcut.parse(raw);
    } catch (JSONException e) {
      return null;
    }
  }

  static void save(Context c, Shortcut s) {
    if (!s.custom()) throw new IllegalArgumentException();
    try {
      if (!prefs(c).edit().putString(s.id, s.json().toString()).commit())
        throw new IllegalStateException("Save failed");
    } catch (JSONException e) {
      throw new IllegalArgumentException(e);
    }
    c.getContentResolver().notifyChange(URI, null);
  }

  static void remove(Context c, Shortcut s) {
    if (!s.custom()) throw new IllegalArgumentException();
    if (!prefs(c).edit().remove(s.id).commit()) throw new IllegalStateException("Delete failed");
    c.getContentResolver().notifyChange(URI, null);
  }

  @Override
  public boolean onCreate() {
    return true;
  }

  @Override
  public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
    if (!URI.equals(uri)) throw new IllegalArgumentException();
    MatrixCursor cursor = new MatrixCursor(new String[] {"shortcut"});
    for (Shortcut s : custom(getContext())) {
      try {
        cursor.addRow(new Object[] {s.json().toString()});
      } catch (JSONException e) {
        throw new IllegalStateException(e);
      }
    }
    cursor.setNotificationUri(getContext().getContentResolver(), URI);
    return cursor;
  }

  @Override
  public String getType(Uri uri) {
    return "vnd.android.cursor.dir/vnd.ypemc.shortcut";
  }

  @Override
  public Uri insert(Uri uri, ContentValues values) {
    throw new UnsupportedOperationException();
  }

  @Override
  public int update(Uri uri, ContentValues values, String sel, String[] args) {
    throw new UnsupportedOperationException();
  }

  @Override
  public int delete(Uri uri, String sel, String[] args) {
    throw new UnsupportedOperationException();
  }
}
