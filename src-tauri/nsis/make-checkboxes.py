"""Erzeugt die zwei Kaestchen-Bilder des Installers (chk-off.bmp, chk-on.bmp): 16x16, 24 Bit, Anti-Aliasing per Supersampling.
Aufruf: python make-checkboxes.py   (im Ordner src-tauri/nsis)"""
import math
import struct

N = 16
SS = 8
BG = (30, 31, 34)        # Flaeche 1E1F22
FIELD = (43, 45, 49)     # Eingabefelder 2B2D31
BORDER = (110, 114, 122)
GREEN = (39, 216, 106)   # Clientfarbe 27D86A
WHITE = (255, 255, 255)


def inside_round(x, y, x0, y0, x1, y1, r):
    if x < x0 or x > x1 or y < y0 or y > y1:
        return False
    cx = min(max(x, x0 + r), x1 - r)
    cy = min(max(y, y0 + r), y1 - r)
    return (x - cx) ** 2 + (y - cy) ** 2 <= r * r


def seg_dist(px, py, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    t = max(0, min(1, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def render(checked):
    rows = []
    for py in range(N):
        row = []
        for px in range(N):
            acc = [0, 0, 0]
            for sy in range(SS):
                for sx in range(SS):
                    x = px + (sx + 0.5) / SS
                    y = py + (sy + 0.5) / SS
                    col = BG
                    if inside_round(x, y, 1.2, 1.2, N - 1.2, N - 1.2, 3.2):
                        if checked:
                            col = GREEN
                            if seg_dist(x, y, 4.3, 8.4, 6.9, 11.0) <= 0.95 or seg_dist(x, y, 6.9, 11.0, 12.0, 5.4) <= 0.95:
                                col = WHITE
                        else:
                            col = BORDER
                            if inside_round(x, y, 2.6, 2.6, N - 2.6, N - 2.6, 2.2):
                                col = FIELD
                    acc = [a + c for a, c in zip(acc, col)]
            n = SS * SS
            row.append(tuple(round(a / n) for a in acc))
        rows.append(row)
    return rows


def write_bmp(path, rows):
    data = bytearray()
    for row in reversed(rows):  # BMP: unten nach oben
        for r, g, b in row:
            data += bytes((b, g, r))
    header = b'BM' + struct.pack('<IHHI', 54 + len(data), 0, 0, 54)
    info = struct.pack('<IiiHHIIiiII', 40, N, N, 1, 24, 0, len(data), 2835, 2835, 0, 0)
    open(path, 'wb').write(header + info + bytes(data))


write_bmp('chk-off.bmp', render(False))
write_bmp('chk-on.bmp', render(True))
print('ok')
