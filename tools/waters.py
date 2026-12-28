"""Turns the rivers and lakes of the countries into app/assets/waters.bin."""
import json
import math
import re
import struct
import zipfile
from collections import defaultdict
from multiprocessing import Pool

import numpy
from PIL import Image, ImageChops, ImageDraw, ImageFilter

from lists import LAND, Unknown, make
from shapes import Map, number, outlines, signed
from sources import SOURCES, area, bounds, fetch, read_layer

RIVERS = SOURCES / 'streams/RiverATLAS_Data_v10_shp.zip'
RIVERS_URL = 'https://figshare.com/ndownloader/files/20087486'
LAKES = SOURCES / 'streams/HydroLAKES_polys_v10_shp.zip'
LAKES_URL = 'https://data.hydrosheds.org/file/hydrolakes/HydroLAKES_polys_v10_shp.zip'
MAP_URL = ('https://s3.dualstack.us-east-1.amazonaws.com/production-raw-data-api/ISO3/{0}/waterways/{2}/'
           'hotosm_{1}_waterways_{2}_geojson.zip')
REGIONS = ['sa_north', 'sa_south', 'af', 'as', 'na', 'eu', 'au', 'si', 'ar']
ROWS = 50000

GRID = 330
LEAST_FLOW = 0.1
LARGE_FLOW = 30
LASTING_FLOW = 3
LEAST_RUNOFF = defaultdict(lambda: 30, BF=5, BW=5, EG=math.inf, ML=10, SD=10, TD=10)

DELTA = [(22.3, -18.7), (22.9, -18.7), (24.1, -18.9), (24.2, -19.6), (23.7, -20), (24.8, -20), (25.2, -20.3),
         (26, -20.3), (26, -21.3), (25.3, -21.5), (24.2, -21.4), (24.2, -20.5), (23.4, -20.3), (22.9, -20.8),
         (22.4, -20.6), (22, -19.2)]

ALL_DRY = 1000000
DESERTS = [(500, [(-13, 16.2), (-5, 15.8), (-3.6, 16.8), (-2.8, 16.8), (0, 16.4), (1, 15.4), (5, 15), (13, 14.4),
                  (17, 13.8), (21, 14.3), (24, 14.6), (28, 13.6), (32.2, 14), (33.7, 17.8), (36, 18), (37.2, 17.6),
                  (37.4, 18.8), (39, 19), (34.9, 29.4), (34.2, 31.4), (32, 31.7), (24, 32), (8, 26), (-7, 26),
                  (-13, 20)]), (ALL_DRY, [(24, 32), (29, 32), (29, 22), (24, 22)]),
           (ALL_DRY, [(-7, 26), (-1, 26), (-1, 17.5), (-7, 17.5)]),
           (90, [(19, -18), (23.2, -18.1), (23.6, -18.7), (24.4, -18.2), (25.2, -18), (26.1, -19.6), (25.9, -21.5),
                 (26.4, -22.5), (25.4, -24.2), (25, -25.2), (22.8, -25), (20.8, -26), (19, -25)]), (ALL_DRY, DELTA),
           (500, [(53.5, 39.5), (55, 38.9), (58.5, 38.4), (62.5, 38.2), (62.9, 37.1), (64.8, 37), (66.2, 37.2),
                  (66.2, 37.5), (65.2, 37.8), (64, 39), (63.6, 40.1), (64.6, 40.4), (66, 40.7), (67.2, 41.5),
                  (67.6, 42.2), (65, 43.9), (61.5, 45.3), (56, 45.5), (54, 44.5), (54.5, 42.5)]),
           (ALL_DRY, [(58, 44), (59.5, 43.8), (61.5, 43.8), (61.5, 46), (58, 46)]),
           (100, [(37.2, 34.7), (38.5, 35.4), (40, 34.6), (41.2, 34), (42.5, 33.2), (44, 31.6), (44, 29), (37, 29),
                  (36.4, 30.5), (36.6, 33.2), (37.2, 34.2)]),
           (100, [(44, 9.1), (48.2, 8.2), (48.2, 7.8), (45.7, 5.2), (45.3, 5.6), (44.6, 7.2)])]

EMPTY = {'BW': 'BWA', 'EG': 'EGY', 'ML': 'MLI', 'TD': 'TCD', 'TM': 'TKM', 'UZ': 'UZB'}
VALLEY = 400
DRIED_UP = -1
CARVED = [(32.6, 31.2), (32.5, 30), (31.3, 30), (30.9, 28.9), (30.7, 28.2), (30.8, 27.6), (31.6, 26.7), (32, 26.1),
          (32.6, 26.1), (32.6, 25.5), (32.9, 24.9), (32.9, 23.4), (32.3, 22.7), (31.4, 22), (37, 22), (34.9, 29.4),
          (34.2, 31.4)]
NOSSOB = [(19.9, -24.7), (20.4, -25.1), (20.65, -25.6), (20.8, -26), (20.75, -26.25), (20.6, -26.45), (20.65, -26.9)]
MISSING = re.compile('Damietta|دمياط|^Suez Canal|[KQG]ara[kqg]um|^Okavango')
MISSING_LAKES = re.compile('Lake (Fitri|Ngami|Burullus|Bardawil)')
DRY = ['AE', 'BH', 'BS', 'CY', 'DJ', 'DZ', 'ER', 'KM', 'KW', 'LY', 'MR', 'NA', 'NE', 'OM', 'QA', 'SA', 'SO', 'TN', 'YE']

UNCLEAR = ['AD', 'AG', 'BB', 'CV', 'DM', 'FM', 'GD', 'GM', 'KI', 'KN', 'LC', 'LI', 'MC', 'MH', 'MT', 'MU', 'MV', 'NR',
           'PW', 'SB', 'SC', 'SG', 'SM', 'ST', 'TO', 'TV', 'VA', 'VC', 'VU', 'WS']

NORTH = 75
DENSITY = 0.15
FULL = 30000
SHARES = 0.4, 0.12
SIZES = (1.5, 15), (1.5, 200)
OFF = (2.2, 1.6, 0.9), (1.2, 1.2, 0.9)
SHORTEST = 3
LONG = 7
OUTSIDE = 3
LAKE = 6
WITHIN = 0.05
MOST_LAKES = 100
ARAL_SEA = 13


def read_columns(file, columns):
    count, start, width = struct.unpack('<IHH', file.read(32)[4:12])
    fields, offset = {}, 1
    for _ in range(start // 32 - 1):
        field = file.read(32)
        fields[field[:11].split(b'\0')[0].decode()] = offset, field[16]
        offset += field[16]
    file.read(start % 32)
    parts = [[] for _ in columns]
    for first in range(0, count, ROWS):
        table = numpy.frombuffer(file.read(min(ROWS, count - first) * width), numpy.uint8).reshape(-1, width)
        for part, column in zip(parts, columns):
            offset, size = fields[column]
            part.append(numpy.array(table[:, offset:offset + size]).view(f'S{size}').ravel().astype(float))
    return [numpy.concatenate(part) for part in parts]


class Shapes:
    def __init__(self, path, name, columns):
        with zipfile.ZipFile(path) as archive:
            shp, shx, dbf = (next(each for each in archive.namelist() if each.endswith(f'{name}.{kind}'))
                             for kind in ('shp', 'shx', 'dbf'))
            self.data = numpy.frombuffer(archive.read(shp), numpy.uint8)
            self.starts = numpy.frombuffer(archive.read(shx)[100:], '>i4')[::2].astype(numpy.int64) * 2 + 8
            with archive.open(dbf) as file:
                self.columns = read_columns(file, columns)
        self.boxes = numpy.vstack([self.data[starts[:, None] + 4 + numpy.arange(32)].view('<f8')
                                   for starts in numpy.array_split(self.starts, len(self.starts) // 100000 + 1)])

    def near(self, box):
        west, south, east, north = self.boxes.T
        return numpy.where((west < box[2]) & (east > box[0]) & (south < box[3]) & (north > box[1]))[0]

    def read(self, i):
        start = self.starts[i] + 36
        parts, points = self.data[start:start + 8].view('<i4')
        firsts = self.data[start + 8:start + 8 + 4 * parts].view('<i4')
        start += 8 + 4 * parts
        return numpy.split(self.data[start:start + 16 * points].view('<f8').reshape(-1, 2), firsts[1:])


class Country:
    def __init__(self, code, rings):
        self.code = code
        west, south, east, north = bounds([point for ring in rings for point in ring])
        self.box = west, south, east, min(north, NORTH)
        self.left, self.top, self.scale = 0, 0, 1
        west, north, east, south = bounds([point for ring in rings for point in self.place(ring)])
        self.scale = GRID / max(east - west, south - north)
        self.left, self.top = west - OUTSIDE / self.scale, north - OUTSIDE / self.scale
        self.shape = Image.new('L', [round(size * self.scale) + 2 * OUTSIDE + 1
                                     for size in (east - west, south - north)])
        for ring in rings:
            ImageDraw.Draw(self.shape).polygon([tuple(point) for point in self.place(ring)], 255, 255)
        self.empty = code in EMPTY
        land, desert = numpy.asarray(self.shape) > 0, self.deserts() > 0
        dots = numpy.count_nonzero(land & ~desert) + self.empty * numpy.count_nonzero(land & desert) / 2
        self.room = DENSITY * (dots + max(dots, FULL)) / 2
        self.land = self.shape.filter(ImageFilter.MaxFilter(3))
        self.around = self.shape.filter(ImageFilter.MaxFilter(2 * OUTSIDE + 1))
        self.known, self.missing, self.areas = Image.new('L', self.shape.size), [], []
        if self.empty:
            self.read_map(EMPTY[code])

    def place(self, points):
        points = numpy.radians(points)
        heights = numpy.log(numpy.tan(math.pi / 4 + points[:, 1] / 2))
        return numpy.column_stack(((points[:, 0] - self.left) * self.scale, (-heights - self.top) * self.scale))

    def deserts(self):
        image = Image.new('F', self.shape.size)
        for flow, ring in DESERTS:
            ImageDraw.Draw(image).polygon([tuple(point) for point in self.place(ring)], flow)
        return numpy.asarray(image)

    def read_map(self, code):
        known, delta = ImageDraw.Draw(self.known), Image.new('L', self.shape.size)
        ImageDraw.Draw(delta).polygon([tuple(point) for point in self.place(DELTA)], 255)
        known.polygon([tuple(point) for point in self.place(CARVED)], 255)
        known.line([tuple(point) for point in self.place(NOSSOB)], 255, 9)
        for name, tags, parts in read_features(code, 'lines'):
            for part in parts:
                line = [(round(x, 2), round(y, 2)) for x, y in self.place(part)]
                if MISSING.search(name) or tags.get('waterway') == 'river' and is_on(delta, line[0]):
                    self.missing.append(line)
                elif tags.get('waterway') in ('river', 'stream', 'wadi'):
                    known.line(line, 255, 3)
        self.areas = [part[:1] for name, tags, parts in read_features(code, 'polygons') if MISSING_LAKES.search(name)
                      for part in parts]

    def rivers(self, shapes):
        near, room = shapes.near(self.box), self.room
        names, next_names, flows, areas = (column[near] for column in shapes.columns)
        x, y = self.place(shapes.boxes[near, :2]).round().astype(int).T
        needed = self.deserts()[y.clip(0, self.land.height - 1), x.clip(0, self.land.width - 1)]
        wet = (flows >= LEAST_FLOW) & (flows * 31536 >= LEAST_RUNOFF[self.code] * areas) | (flows >= LARGE_FLOW)
        wet &= flows >= needed
        found = numpy.flatnonzero(wet | self.empty & (areas >= VALLEY) & (needed < ALL_DRY))
        left = dict(zip(names, range(len(near))))
        found = found[numpy.argsort(-areas[found])]
        for i in found[wet[found]]:
            while i is not None and left.pop(names[i], None) is not None:
                line = [tuple(point) for point in self.place(shapes.read(near[i])[0])]
                if any(is_on(self.land, point) for point in line):
                    yield areas[i], flows[i], names[i], next_names[i], line
                    room -= length(line)
                i = left.get(next_names[i]) if flows[i] >= max(LASTING_FLOW, needed[i]) else None
            if room < 0:
                break
        for i in found[~wet[found]]:
            if names[i] in left:
                line = [tuple(point) for point in self.place(shapes.read(near[i])[0])]
                if (any(is_on(self.land, point) for point in line)
                        and 2 * sum(is_on(self.known, point) for point in line) > len(line)):
                    yield areas[i], DRIED_UP, names[i], next_names[i], line

    def lakes(self, shapes, aral_sea):
        image = Image.new('L', (3 * self.land.width, 3 * self.land.height))
        shape, around = self.shape.resize(image.size, Image.NEAREST), self.around.copy()
        for ring in outlines(around):
            if area(ring) > 0:
                ImageDraw.Draw(around).polygon(ring, 255)
        sizes = shapes.boxes[:, 2:] - shapes.boxes[:, :2]
        found = [i for i in shapes.near(self.box) if math.radians(max(sizes[i])) * self.scale > 1]
        for parts in [*(aral_sea if shapes.columns[0][i] == ARAL_SEA else shapes.read(i) for i in found), *self.areas]:
            lake = Image.new('L', image.size)
            rings = [[(3 * x, 3 * y) for x, y in self.place(part)] for part in parts]
            for ring in rings:
                ImageDraw.Draw(lake).polygon(ring, 0 if area(ring) > 0 and len(rings) > 1 else 255)
            if ImageChops.darker(lake, shape).histogram()[255] >= -WITHIN * sum(map(area, rings)):
                image = ImageChops.lighter(image, lake)
        image = image.reduce(3).point(lambda value: 255 if value > 127 else 0)
        dots = numpy.asarray(ImageChops.darker(image, self.land)) > 0

        def size(ring):
            left, top, right, bottom = bounds(ring)
            return area(ring) if area(ring) > 0 else numpy.count_nonzero(dots[top:bottom, left:right])

        rings = [ring for ring in outlines(ImageChops.darker(image, around)) if size(ring) >= LAKE]
        return [simplify(ring + ring[:1], 1) for ring in sorted(rings, key=lambda ring: -abs(area(ring)))[:MOST_LAKES]]

    def encode(self, rivers, lakes):
        chosen, total = [], 0
        for river in sorted(rivers, reverse=True):
            if river[1] != DRIED_UP and total < self.room:
                total += length(river[4])
                chosen.append(river)
        sizes, larger, most = {}, total, max(river[1] for river in chosen)
        for river in sorted(chosen, key=lambda river: river[1]):
            larger -= length(river[4])
            size = sum(larger < share * total and river[1] >= flow for share, flow in zip(SHARES, SIZES[self.empty]))
            sizes[river[2]] = 2 if river[1] > most / 2 else size
        groups = [], [], []
        for river in reversed(chosen):
            groups[sizes[river[2]]].append(river)
            sizes[river[3]] = max(sizes.get(river[3], 0), sizes[river[2]])
        dry = connect([river for river in rivers if river[1] == DRIED_UP])
        lines = [[line for line in self.cut(connect(group)) if length(line) > SHORTEST] for group in groups]
        lines[0] += [line for line in self.cut(dry) if math.dist(line[0], line[-1]) > LONG]
        lines[1] += [line for line in self.cut(self.others(groups[2])) if length(line) > SHORTEST]
        lines = [[simplify(line, off) for line in group] for group, off in zip(lines, OFF[self.empty])]
        return b''.join(map(encode, (lakes, *lines)))

    def others(self, rivers):
        image = Image.new('L', self.shape.size)
        for river in rivers:
            ImageDraw.Draw(image).line(river[4], 255, 5)
        starts = {line[0]: i for i, line in enumerate(self.missing)}
        lines = connect([(length(line), 0, i, starts.get(line[-1]), line) for i, line in enumerate(self.missing)])
        for line in sorted(lines, key=length, reverse=True):
            apart = [not is_on(image, point) for point in line]
            ends = [0, *numpy.flatnonzero(numpy.diff(apart)) + 1, len(line)]
            yield from (line[max(a - 1, 0):b + 1] for a, b in zip(ends, ends[1:]) if apart[a])
            ImageDraw.Draw(image).line(line, 255, 3)

    def cut(self, lines):
        for line in lines:
            part = []
            for point in line + [(-1, -1)]:
                if is_on(self.around, point):
                    part.append(point)
                elif part:
                    if 2 * sum(is_on(self.land, point) for point in part) > len(part):
                        yield part
                    part = []


def read_features(code, kind):
    path = fetch(SOURCES / f'streams/map/{code}_{kind}.zip', MAP_URL.format(code, code.lower(), kind))
    with zipfile.ZipFile(path) as file:
        data = json.loads(file.read(next(name for name in file.namelist() if name.endswith('.geojson'))))
    for tags, shape in ((feature['properties'], feature['geometry']) for feature in data['features']):
        parts = shape['coordinates'] if 'Multi' in shape['type'] else [shape['coordinates']]
        yield tags.get('name:en') or tags.get('name') or '', tags, parts


def is_on(image, point):
    x, y = map(round, point)
    return 0 <= x < image.width and 0 <= y < image.height and image.getpixel((x, y)) > 0


def length(line):
    return sum(map(math.dist, line, line[1:]))


def connect(rivers):
    known = {river[2]: river for river in rivers}
    main = {}
    for river in sorted(rivers):
        main[river[3]] = river[2]
    for river in rivers:
        if river[2] not in main:
            line = river[4]
            while main.get(river[3]) == river[2] and river[3] in known:
                river = known[river[3]]
                line = line + river[4][1:]
            yield line


def simplify(points, tolerance):
    keep, pending = {0, len(points) - 1}, [(0, len(points) - 1)]
    while pending:
        a, b = pending.pop()
        if b - a > 1:
            far, middle = max((off_line(points[i], points[a], points[b]), i) for i in range(a + 1, b))
            if far > tolerance:
                keep.add(middle)
                pending += (a, middle), (middle, b)
    return [points[i] for i in sorted(keep)]


def off_line(point, a, b):
    length = math.dist(a, b)
    if not length:
        return math.dist(point, a)
    return abs((b[0] - a[0]) * (a[1] - point[1]) - (a[0] - point[0]) * (b[1] - a[1])) / length


def encode(lines):
    data, last = number(len(lines)), (0, 0)
    for line in sorted([(round(x), round(y)) for x, y in line] for line in lines):
        data += number(len(line))
        for point in line:
            data += signed(point[0] - last[0]) + signed(point[1] - last[1])
            last = point
    return data


def read_region(job):
    region, countries = job
    if region == 'lakes':
        shapes = Shapes(fetch(LAKES, LAKES_URL), 'HydroLAKES_polys_v10', ['Hylak_id'])
        aral_sea = next(parts for fields, parts in read_layer('ne_10m_lakes', 'physical')
                        if fields['name'] == 'South Aral Sea')
        return {code: country.lakes(shapes, aral_sea) for code, country in countries.items()}
    shapes = Shapes(RIVERS, f'RiverATLAS_v10_{region}', ['HYRIV_ID', 'NEXT_DOWN', 'DIS_AV_CMS', 'UPLAND_SKM'])
    return {code: list(country.rivers(shapes)) for code, country in countries.items()}


def main():
    if not RIVERS.exists():
        raise Unknown(f'The page of the rivers refuses programs. Download {RIVERS_URL} by hand to {RIVERS}.')
    world = Map()
    countries = {code: Country(code, rings) for code, rings in world.main.items() if code not in DRY + UNCLEAR}
    with Pool() as pool:
        lakes, *regions = pool.map(read_region, [(region, countries) for region in ['lakes', *REGIONS]], 1)
    data = b''
    for code, country in countries.items():
        waters = country.encode([river for region in regions for river in region[code]], lakes[code])
        data += number(world.codes.index(code)) + number(len(waters)) + waters
    return [data]


if __name__ == '__main__':
    make(main, ['waters.bin'], LAND)
