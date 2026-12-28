"""Turns the flags of flag-icons into app/assets/flags.bin."""
import base64
import io
import math
import struct
import subprocess
import tempfile
import urllib.request
import zipfile
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

from lists import ROOT, make, read_codes

NAME = 'flag-icons-7.9.0'
SOURCE = ROOT / f'sources/flags/{NAME}.zip'
URL = 'https://github.com/lipis/flag-icons/archive/refs/tags/v7.9.0.zip'
FIREFOX = r'C:\Program Files\Mozilla Firefox\firefox.exe'

WIDTH, HEIGHT = 400, 300
COLUMNS = 14
PALETTE = 32
CLEAR = 0, 0, 0, 0
SAME = {'TD', 'RO'}, {'ID', 'MC'}


def render(codes):
    if not SOURCE.exists():
        SOURCE.parent.mkdir(parents=True, exist_ok=True)
        urllib.request.urlretrieve(URL, SOURCE)
    with zipfile.ZipFile(SOURCE) as archive:
        flags = [base64.b64encode(archive.read(f'{NAME}/flags/4x3/{code.lower()}.svg')).decode() for code in codes]
    images = ''.join(f'<img width={WIDTH} height={HEIGHT} src="data:image/svg+xml;base64,{flag}">' for flag in flags)
    rows = math.ceil(len(codes) / COLUMNS)
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as folder:
        page, screenshot = Path(folder, 'flags.html'), Path(folder, 'flags.png')
        page.write_text(f'<body style="margin:0;font-size:0;width:{COLUMNS * WIDTH}px">{images}')
        subprocess.run([FIREFOX, '--wait-for-browser', '--headless', '--no-remote', '--profile', folder,
                        f'--window-size={COLUMNS * WIDTH},{rows * HEIGHT}', '--screenshot', screenshot, page.as_uri()],
                       check=True, capture_output=True)
        sheet = Image.open(screenshot).convert('RGB')
    for i in range(len(codes)):
        x, y = i % COLUMNS * WIDTH, i // COLUMNS * HEIGHT
        yield sheet.crop((x, y, x + WIDTH, y + HEIGHT)).quantize(PALETTE, dither=Image.Dither.NONE).convert('RGBA')


def main_colors(flag):
    groups = []
    for count, color in sorted(flag.getcolors(), reverse=True):
        if color == CLEAR:
            continue
        similar = next((group for group in groups if math.dist(group[0], color) < 80), None)
        if similar:
            similar[1] += count
        else:
            groups.append([color, count])
    total = sum(count for _, count in groups)
    return [(color[:3], round(100 * count / total)) for color, count in groups if count / total > 0.015]


class Look:
    def __init__(self, flag, colors):
        picture = Image.new('RGBA', flag.size, 'white')
        picture.alpha_composite(flag)
        picture = picture.convert('RGB')
        self.colors = colors
        self.layout = pixels(picture.resize((4, 3), Image.Resampling.BOX))
        small = picture.resize((120, 90), Image.Resampling.BOX)
        self.lines = []
        for x, y in (3, 0), (0, 3):
            change = ImageChops.difference(small, ImageChops.offset(small, x, y)).convert('L').crop((3, 3, 120, 90))
            lines = change.point(lambda value: 255 * (value > 30)).resize((24, 18), Image.Resampling.BOX)
            self.lines += pixels(lines.filter(ImageFilter.BoxBlur(1)))

    def pattern_distance(self, other):
        total = sum(self.lines) + sum(other.lines)
        return 100 * sum(abs(a - b) for a, b in zip(self.lines, other.lines)) / max(1, total)

    def distance(self, other):
        colors = (missing(self.colors, other.colors) + missing(other.colors, self.colors)) / 2
        layout = sum(map(math.dist, self.layout, other.layout)) / len(self.layout)
        return colors + 0.3 * layout + 0.5 * self.pattern_distance(other)


def pixels(image):
    return list(image.get_flattened_data())


def missing(colors, others):
    return sum(max(0, share - sum(other for near, other in others if math.dist(near, color) < 75))
               for color, share in colors)


def look_alikes(code, looks):
    others = [other for other in looks if other != code and {code, other} not in SAME]
    alike = sorted(others, key=lambda other: looks[code].distance(looks[other]))[:6]
    pattern = sorted(others, key=lambda other: looks[code].pattern_distance(looks[other]))
    return alike + [other for other in pattern if other not in alike][:2]


def main():
    codes = read_codes()
    flags = dict(zip(codes, render(codes)))
    ImageDraw.floodfill(flags['NP'], (WIDTH - 1, 0), CLEAR)
    looks = {code: Look(flag, main_colors(flag)) for code, flag in flags.items()}
    data = b''
    for code, flag in flags.items():
        colors = looks[code].colors
        image = io.BytesIO()
        flag.save(image, 'WEBP', lossless=True, quality=90, method=4)
        data += code.encode() + bytes([len(colors)]) + b''.join(bytes([*color, share]) for color, share in colors)
        data += bytes(codes.index(other) for other in look_alikes(code, looks))
        data += struct.pack('>I', len(image.getvalue())) + image.getvalue()
    return [data]


if __name__ == '__main__':
    make(main, ['flags.bin'])
