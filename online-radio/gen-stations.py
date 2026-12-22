#!/usr/bin/env python3
"""Turn res/stations.txt into player.StationData at build time.

The phone only accepts a plain J2ME JAR (classes + manifest), so the
station list is compiled into the classes instead of being stored as a
resource inside the JAR.  The editable source is still the text file.
"""
import json
import os
import sys

PALETTE = [
    0x1E3A8A, 0xB91C1C, 0x0F766E, 0x7C2D12,
    0x9D174D, 0x4C1D95, 0x111827, 0x065F46,
    0x1D4ED8, 0x374151, 0x92400E, 0x155E75,
]


def main():
    if len(sys.argv) != 3:
        sys.exit("usage: gen-stations.py stations.txt out-dir")
    src, out = sys.argv[1], sys.argv[2]

    names, urls, colors = [], [], []
    with open(src, "r", encoding="utf-8-sig") as fh:
        for raw in fh:
            line = raw.strip()
            if not line or line.startswith("#"):
                continue
            parts = line.split("|", 2)
            if len(parts) < 2:
                continue
            name = parts[0].strip()
            url = parts[1].strip()
            if not name or not url:
                continue
            color = PALETTE[len(names) % len(PALETTE)]
            if len(parts) == 3:
                col = parts[2].strip()
                try:
                    if len(col) == 6:
                        color = int(col, 16)
                except ValueError:
                    pass
            names.append(name)
            urls.append(url)
            colors.append(color)

    if not names:
        sys.exit("no stations found in " + src)

    pkg = os.path.join(out, "player")
    os.makedirs(pkg, exist_ok=True)
    with open(os.path.join(pkg, "StationData.java"), "w",
              encoding="utf-8", newline="\n") as fh:
        fh.write("package player;\n\n")
        fh.write("/* Generated from res/stations.txt. Do not edit. */\n")
        fh.write("final class StationData {\n\n")
        fh.write("    static final String[] names = {\n")
        for i, name in enumerate(names):
            comma = "," if i + 1 < len(names) else ""
            fh.write("        " + json.dumps(name, ensure_ascii=False)
                     + comma + "\n")
        fh.write("    };\n\n")
        fh.write("    static final String[] urls = {\n")
        for i, url in enumerate(urls):
            comma = "," if i + 1 < len(urls) else ""
            fh.write("        " + json.dumps(url, ensure_ascii=False)
                     + comma + "\n")
        fh.write("    };\n\n")
        fh.write("    static final int[] colors = {\n")
        for i, color in enumerate(colors):
            comma = "," if i + 1 < len(colors) else ""
            fh.write("        0x%06X%s\n" % (color, comma))
        fh.write("    };\n")
        fh.write("}\n")
    print("stations: %d" % len(names))


if __name__ == "__main__":
    main()
