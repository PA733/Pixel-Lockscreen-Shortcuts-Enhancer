package com.ypemc.keyguardshortcuts;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.res.Resources;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class SystemUiIcons {
  static final String PACKAGE = "com.android.systemui";
  static final String DEFAULT = "ic_apps_expressive";

  // Familiar names for the original icons also remain searchable in the current locale.
  private static final Map<String, Integer> LABELS =
      Map.ofEntries(
          Map.entry(DEFAULT, R.string.i_apps),
          Map.entry("ic_star", R.string.i_star),
          Map.entry("ic_camera", R.string.i_camera),
          Map.entry("ic_qr_code_scanner", R.string.i_scan),
          Map.entry("ic_wallet_lockscreen", R.string.i_wallet),
          Map.entry("ic_account_circle", R.string.i_person),
          Map.entry("ic_location", R.string.i_location),
          Map.entry("ic_mic_expressive", R.string.i_mic),
          Map.entry("ic_alarm", R.string.i_alarm),
          Map.entry("ic_settings", R.string.i_settings),
          Map.entry("ic_favorite", R.string.i_heart));

  record Icon(int id, String name, String label, String searchable) {}

  static String label(Context context, String name) {
    Integer translated = LABELS.get(name);
    if (translated != null) return context.getString(translated);
    String words = name.startsWith("ic_") ? name.substring(3) : name;
    return words.replace('_', ' ');
  }

  static List<Icon> load(Context context, Context host, String selected) throws IOException {
    ApplicationInfo app = host.getApplicationInfo();
    Map<Integer, Integer> ranges = new HashMap<>();
    readTable(app.sourceDir, ranges);
    if (app.splitSourceDirs != null)
      for (String split : app.splitSourceDirs) readTable(split, ranges);
    Resources res = host.getResources();
    List<Icon> icons = new ArrayList<>();
    for (var range : ranges.entrySet()) {
      for (int entry = 0; entry < range.getValue(); entry++) {
        int id = range.getKey() | entry;
        try {
          if (!res.getResourceTypeName(id).equals("drawable")
              || !res.getResourcePackageName(id).equals(PACKAGE)) break;
          String name = res.getResourceEntryName(id);
          String label = label(context, name);
          icons.add(new Icon(id, name, label, (name + " " + label).toLowerCase(Locale.ROOT)));
        } catch (Resources.NotFoundException hole) {
          // Resource IDs can have gaps, including at the beginning of a type.
        }
      }
    }
    icons.sort(
        Comparator.<Icon>comparingInt(i -> rank(i.name, selected)).thenComparing(Icon::name));
    return icons;
  }

  private static int rank(String name, String selected) {
    if (name.equals(selected)) return 0;
    if (LABELS.containsKey(name)) return 1;
    if (name.startsWith("ic_")) return 2;
    return name.startsWith("qs_") ? 3 : 4;
  }

  // resources.arsc (androidfw/ResourceTypes.h): only read package and type-spec headers.
  // Ask Android for the actual names and drawables, so overlays and configuration are respected.
  private static void readTable(String apk, Map<Integer, Integer> ranges) throws IOException {
    try (ZipFile zip = new ZipFile(apk)) {
      ZipEntry table = zip.getEntry("resources.arsc");
      if (table == null) return;
      try (DataInputStream in = new DataInputStream(zip.getInputStream(table))) {
        readChunks(in, table.getSize(), 0, 0, ranges);
      }
    }
  }

  private static void readChunks(
      DataInputStream in,
      long remaining,
      int packageId,
      int typeOffset,
      Map<Integer, Integer> ranges)
      throws IOException {
    while (remaining > 0) {
      int type = Short.toUnsignedInt(Short.reverseBytes(in.readShort()));
      int header = Short.toUnsignedInt(Short.reverseBytes(in.readShort()));
      long size = Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
      if (header < 8 || size < header || size > remaining)
        throw new IOException("Invalid resource chunk");
      remaining -= size;
      if (type == 0x0002) { // ResTable_header
        in.skipNBytes(header - 8);
        readChunks(in, size - header, 0, 0, ranges);
      } else if (type == 0x0200 && header >= 284) { // ResTable_package
        int id = Integer.reverseBytes(in.readInt());
        in.skipNBytes(272);
        int offset = 0;
        if (header >= 288) {
          offset = Integer.reverseBytes(in.readInt());
          in.skipNBytes(header - 288);
        } else in.skipNBytes(header - 284);
        readChunks(in, size - header, id, offset, ranges);
      } else if (type == 0x0202 && header >= 16) { // ResTable_typeSpec
        int typeId = in.readUnsignedByte() + typeOffset;
        in.skipNBytes(3);
        int count = Integer.reverseBytes(in.readInt());
        if (count < 0 || count > 0x10000) throw new IOException("Invalid entry count");
        ranges.merge((packageId << 24) | (typeId << 16), count, Math::max);
        in.skipNBytes(size - 16);
      } else {
        in.skipNBytes(size - 8);
      }
    }
  }
}
