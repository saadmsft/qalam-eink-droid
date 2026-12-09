#!/usr/bin/env python3
"""Generate a crisp warm-amber E-Ink macOS app icon (1024x1024 PNG + .iconset -> .icns) using zero external deps."""

import math
import os
import struct
import subprocess
import sys
import zlib
from pathlib import Path


def write_png(path: Path, width: int, height: int, rgba: bytearray):
    def chunk(tag: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = bytearray()
    stride = width * 4
    for y in range(height):
        raw.append(0)  # filter type 0
        raw.extend(rgba[y * stride:(y + 1) * stride])

    png = bytearray(b"\x89PNG\r\n\x1a\n")
    png.extend(chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)))
    png.extend(chunk(b"IDAT", zlib.compress(bytes(raw), 9)))
    png.extend(chunk(b"IEND", b""))
    path.write_bytes(png)


def render_qalam_icon(size: int = 1024) -> bytearray:
    buf = bytearray(size * size * 4)
    # Warm Amber Paper (#F4EBD0) inside deep Ink (#1A160E) macOS squircle badge
    paper = (244, 235, 208)
    ink = (26, 22, 14)
    gold_border = (195, 168, 108)

    cx = cy = size / 2.0
    pad = size * 0.08
    half = size / 2.0 - pad
    corner = size * 0.21

    # Inner Rub el Hizb geometry sizes
    r_sq = size * 0.255
    r_dia = r_sq * 1.38
    stroke = size * 0.028

    for y in range(size):
        dy = abs(y - cy)
        for x in range(size):
            dx = abs(x - cx)
            # Rounded square SDF
            qx = max(dx - (half - corner), 0.0)
            qy = max(dy - (half - corner), 0.0)
            dist = math.hypot(qx, qy) - corner
            if dist > 0.5:
                continue  # transparent outside icon

            # Subtle alpha antialias on outer rounded edge
            alpha = int(max(0.0, min(1.0, 0.5 - dist)) * 255)
            # Outer ink frame + warm amber paper interior
            if dist > -size * 0.036:
                r, g, b = ink
            elif dist > -size * 0.048:
                r, g, b = gold_border
            else:
                r, g, b = paper

                # Axis-aligned square stroke
                in_sq_stroke = (
                    (abs(dx - r_sq) <= stroke / 2.0 and dy <= r_sq + stroke / 2.0)
                    or (abs(dy - r_sq) <= stroke / 2.0 and dx <= r_sq + stroke / 2.0)
                )
                # 45-degree rotated diamond stroke (|dx| + |dy| = r_dia)
                in_dia_stroke = abs((dx + dy) - r_dia) <= stroke * 0.72

                # Central calligraphy nib diamond + slit
                nx = (x - cx) / (size * 0.095)
                ny = (y - cy) / (size * 0.165)
                in_nib = (abs(nx) + abs(ny)) <= 1.0
                in_slit = abs(x - cx) <= size * 0.011 and y >= cy and y <= cy + size * 0.165
                in_hole = math.hypot(x - cx, y - (cy - size * 0.01)) <= size * 0.022

                if in_sq_stroke or in_dia_stroke or (in_nib and not in_slit and not in_hole):
                    r, g, b = ink

            idx = (y * size + x) * 4
            buf[idx] = r
            buf[idx + 1] = g
            buf[idx + 2] = b
            buf[idx + 3] = alpha
    return buf


def main():
    import tempfile
    out_icns = Path(sys.argv[1])
    out_icns.parent.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory() as tmp:
        work_dir = Path(tmp)
        iconset = work_dir / "QALAM.iconset"
        iconset.mkdir(parents=True, exist_ok=True)

        master_png = work_dir / "icon_1024.png"
        print("Rendering 1024x1024 warm amber QALAM icon...")
        rgba = render_qalam_icon(1024)
        write_png(master_png, 1024, 1024, rgba)

        sizes = [
            (16, "icon_16x16.png"),
            (32, "icon_16x16@2x.png"),
            (32, "icon_32x32.png"),
            (64, "icon_32x32@2x.png"),
            (128, "icon_128x128.png"),
            (256, "icon_128x128@2x.png"),
            (256, "icon_256x256.png"),
            (512, "icon_256x256@2x.png"),
            (512, "icon_512x512.png"),
            (1024, "icon_512x512@2x.png"),
        ]
        for px, name in sizes:
            subprocess.run(
                ["sips", "-z", str(px), str(px), str(master_png), "--out", str(iconset / name)],
                check=True,
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )

        subprocess.run(["iconutil", "-c", "icns", str(iconset), "-o", str(out_icns)], check=True)
    print(f"Generated {out_icns} ({out_icns.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()
