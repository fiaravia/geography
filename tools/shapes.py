"""Turns the outlines of the countries into app/assets/shapes.bin."""
import functools
import math
import struct
from collections import defaultdict
from multiprocessing import Pool

from PIL import Image, ImageChops, ImageDraw

from lists import LAND, Unknown, make, read_codes, read_places
from sources import (Atlas, Land, area, bounds, contains, edges, grow, inside, midpoint, read_layer, read_outline,
                     stitch, unroll)

MERGED = {'SOL': 'SO', 'CYN': 'CY', 'CNM': 'CY', 'WSB': 'CY', 'ESB': 'CY', 'USG': 'CU', 'HK': 'CN', 'MO': 'CN',
          'AX': 'FI'}

OUTLINES = {
    'AD': 'AND', 'AG': 'ATG', 'AM': 'ARM', 'BB': 'BRB', 'BH': 'BHR', 'BI': 'BDI', 'BN': 'BRN', 'BT': 'BTN', 'BZ': 'BLZ',
    'CR': 'CRI', 'CV': 'CPV', 'CY': 'CYP', 'DM': 'DMA', 'DO': 'DOM', 'GD': 'GRD', 'GM': 'GMB', 'GQ': 'GNQ', 'HT': 'HTI',
    'JM': 'JAM', 'KM': 'COM', 'KN': 'KNA', 'KW': 'KWT', 'LB': 'LBN', 'LC': 'LCA', 'LI': 'LIE', 'LS': 'LSO', 'LT': 'LTU',
    'LU': 'LUX', 'LV': 'LVA', 'MC': 'MCO', 'ME': 'MNE', 'MK': 'MKD', 'MT': 'MLT', 'MU': 'MUS', 'NR': 'NRU', 'QA': 'QAT',
    'SG': 'SGP', 'SI': 'SVN', 'SL': 'SLE', 'SM': 'SMR', 'SR': 'SUR', 'ST': 'STP', 'SV': 'SLV', 'SZ': 'SWZ', 'TG': 'TGO',
    'TL': 'TLS', 'TT': 'TTO', 'VA': 'VAT', 'VC': 'VCT', 'WS': 'WSM', 'XK': 'XKX'}
COASTS = ['DJ', 'EE']
ATOLLS = ['FM', 'KI', 'MH', 'MV', 'PW', 'SC', 'TO', 'TV']

ISLANDS = {
    'Jeju': (126.55, 33.38), 'Stewart Island': (167.9, -47.0), 'Fernando de Noronha': (-32.42, -3.85),
    'Corfu': (19.8, 39.6), 'Isle of Skye': (-6.25, 57.3), 'Isle of Wight': (-1.3, 50.68), 'Bornholm': (14.92, 55.13),
    'Öland': (16.65, 56.75), 'Rügen': (13.4, 54.45), 'Krk': (14.6, 45.08), 'Gozo': (14.25, 36.05),
    'Djerba': (10.87, 33.8), 'Nosy Be': (48.25, -13.33), 'Rodrigues': (63.42, -19.72), 'Robben Island': (18.37, -33.81),
    'Qeshm': (55.9, 26.8), 'Masirah': (58.8, 20.45), 'Langkawi': (99.8, 6.37), 'Penang': (100.25, 5.37),
    'Koh Samui': (100.0, 9.5), 'Phú Quốc': (103.98, 10.23), 'Babeldaob': (134.58, 7.5), 'Roatán': (-86.4, 16.37),
    'Eleuthera': (-76.2, 25.05), 'Surtsey': (-20.6, 63.3), 'Hainan': (109.8, 19.2), 'Kodiak Island': (-153.5, 57.4),
    'Zanzibar': (39.35, -6.1), 'Bikini Atoll': (165.2, 11.4, 165.6, 11.75), 'Grenadines': (-61.65, 12.28, -61.1, 13.06),
    'Nevis': (-62.58, 17.15), 'Cocos Island': (-87.06, 5.53), 'Bijagós Islands': (-16.6, 10.8, -15.3, 11.7),
    'Agaléga': (56.4, -10.6, 56.8, -10.2), 'Praslin': (55.73, -4.32), 'Aldabra': (46.1, -9.6, 46.6, -9.2),
    'Comino': (14.336, 36.012), 'Bubiyan': (48.2, 29.77), 'Failaka': (48.33, 29.44),
    'Hawar Islands': (50.65, 25.5, 50.9, 25.8), 'Sentosa': (103.83, 1.248), 'Kwajalein': (166.7, 8.5, 168, 9.6),
    'Gilbert Islands': (172, -3.5, 177, 4), 'Funafuti': (178.9, -8.8, 179.3, -8.3),
    'Nanumea': (175.9, -5.8, 176.3, -5.5), 'Kerguelen': (68, -50.2, 71, -48.2), 'Bermuda': (-65.1, 32.1, -64.4, 32.6),
    'Cocos (Keeling) Islands': (96.6, -12.4, 97.2, -11.7)}

LAGOONS = ['Curonian Lagoon']

CRIMEA = 34.1, 44.95
WESTERN_SAHARA = 27 + 40 / 60
SVALBARD = 74
KAZUNGULA = 25.26, -17.794
TARAWA = 173.09, 1.36

EARTH = 6371
SMALLEST_ISLAND = 15
DETAILED = 200
NARROW = 0.5
SMALL = 100
SMALL_SEA = 500
FAR = 50
GRID = 48
UNIT = 1e-5


def read_borders(name):
    borders, labels = defaultdict(list), {}
    for fields, rings in read_layer(name):
        code = fields['adm0_a3'] if fields['iso_a2_eh'] == '-99' else fields['iso_a2_eh']
        borders[MERGED.get(code, code)] += [ring[:-1] for ring in rings]
        label = sum(map(len, rings)), float(fields['label_x']), float(fields['label_y'])
        labels[code] = max(labels.get(code, (0,)), label)
    return borders, {code: label[1:] for code, label in labels.items()}


def outlines(image):
    padded = Image.new('L', (image.width + 2, image.height + 2))
    padded.paste(image, (1, 1))
    sides = {}
    for shift, a, b in (((0, 1), (0, 0), (1, 0)), ((-1, 0), (1, 0), (1, 1)),
                        ((0, -1), (1, 1), (0, 1)), ((1, 0), (0, 1), (0, 0))):
        edge = ImageChops.subtract(padded, ImageChops.offset(padded, *shift)).tobytes()
        position = edge.find(b'\xff')
        while position >= 0:
            y, x = divmod(position, padded.width)
            sides[(x + a[0] - 1, y + a[1] - 1), (x + b[0] - 1, y + b[1] - 1)] = None
            position = edge.find(b'\xff', position + 1)
    return stitch(sides)


def cut(ring, latitude, side):
    result = []
    for (x1, y1), (x2, y2) in zip(ring, ring[1:] + ring[:1]):
        if side * (y1 - latitude) >= 0:
            result.append((x1, y1))
        if (y1 - latitude) * (y2 - latitude) < 0:
            result.append((x1 + (x2 - x1) * (latitude - y1) / (y2 - y1), latitude))
    return result


def correct(borders, labels):
    crimea = next(ring for ring in borders['RU'] if contains(ring, CRIMEA))
    borders['RU'].remove(crimea)
    borders['UA'].append(crimea)

    corner = min(borders['BW'][0], key=lambda point: math.dist(point, KAZUNGULA))
    ferry = corner[0] + 0.001, corner[1] - 0.001
    for code, points in ('BW', [corner, ferry]), ('ZM', [ferry, corner]), ('ZW', [ferry]):
        ring = borders[code][0]
        index = ring.index(corner)
        ring[index:index + 1] = points

    morocco = borders['MA']
    borders['MA'] = [cut(ring, WESTERN_SAHARA, 1) for ring in morocco]
    borders['EH'] += [cut(ring, WESTERN_SAHARA, -1) for ring in morocco]

    israel = read_borders('ne_10m_admin_0_countries_iso')[0]['IL']
    before, after = edges(borders['IL']), edges(israel)
    occupied = [edge for edge in before if edge not in after] + [(b, a) for a, b in after if (a, b) not in before]
    for ring in stitch(dict.fromkeys(occupied)):
        borders['SY' if ring[0][0] > 35.6 else 'PS'].append(ring)
    borders['IL'] = israel

    labels['KI'] = TARAWA


def refine(borders, code, outline):
    owner = owners(borders)
    moved, old, new = {}, defaultdict(list), defaultdict(list)
    for ring in borders[code]:
        pieces = arcs(ring, owner)
        if all(beyond is None for _, beyond in pieces):
            continue
        finer = min(outline, key=lambda other: math.dist(bounds(ring), bounds(other)))
        for points, beyond in pieces:
            line = follow(finer, points[0], points[-1])
            moved[points[0]] = line[0]
            old[beyond] += zip(points[1:], points)
            new[beyond] += zip(line[1:], line)
    for other in filter(None, old):
        gone = set(old[other])
        kept = [(moved.get(a, a), moved.get(b, b)) for a, b in edges(borders[other]) if (a, b) not in gone]
        borders[other] = stitch(dict.fromkeys(kept + new[other]))
    borders[code] = outline


def refine_coast(borders, code, continents):
    owner = owners(borders)
    for ring in borders[code]:
        pieces = arcs(ring, owner)
        if any(beyond for _, beyond in pieces):
            coast = min(continents, key=lambda other: min(math.dist(ring[0], point) for point in other))
            ring[:] = [point for points, beyond in pieces
                       for point in (points[:-1] if beyond
                                     else points[:1] + tuple(follow(coast, points[0], points[-1])))]


def follow(ring, start, end):
    first, last = (min(range(len(ring)), key=lambda i: math.dist(ring[i], point)) for point in (start, end))
    return ring[first:last + 1] if first < last else ring[first:] + ring[:last + 1]


def refine_islands(borders, land):
    owner = owners(borders)
    for code, rings in borders.items():
        if code in ATOLLS:
            found = [other for ring in rings for other in land.within(around_atoll(ring))]
        elif code not in OUTLINES:
            found = [other for ring in rings for other in ([ring] if has_border(ring, owner) else detailed(ring, land))]
        else:
            continue
        borders[code] = list({id(ring): ring for ring in found}.values())


def around_atoll(ring):
    return grow(bounds(ring), 0.7)


def has_border(ring, owner):
    return any((b, a) in owner for a, b in edges([ring]))


def detailed(ring, land):
    for group in ISLANDS.values():
        if len(group) == 4 and inside(midpoint(ring), group):
            return land.within(group)
    box = bounds(ring)
    near = land.within(grow(box, 0.03 + 0.1 * extent(box)))
    if near:
        best = max(near, key=lambda other: overlap(bounds(other), box))
        for found in [best], land.within(box):
            if found and overlap(functools.reduce(join, map(bounds, found)), box) > 0.5:
                return found
    return [ring]


def find_spots(atlas):
    return {name: (countries, find_spot(atlas, name)) for sort, name, countries in read_places() if sort == 'ISLAND'}


def find_spot(atlas, name):
    if name in ISLANDS:
        west, south, *corner = ISLANDS[name]
        return [(west, south), (west, corner[1]), tuple(corner), (corner[0], south)] if corner else [(west, south)]
    return max(atlas.lines('ISLAND', name), key=lambda line: spread(bounds(line)))


def find_islands(borders, codes, land, spots):
    result = {}
    others = [ring for code in borders if code not in codes for ring in borders[code]]
    for name, (countries, spot) in spots.items():
        rings = [ring for code in countries for ring in borders[code]] + others
        if len(spot) > 1:
            group = [Part(ring, spot[0]) for ring in rings if contains(spot, midpoint(ring))]
            found = closest(rings, bounds(spot)) or [part.ring for part in without_specks(group)]
        else:
            island = land.at(spot[0])
            found = closest(rings, bounds(island))
            if not found:
                borders[countries[0]].append(island)
                found = [island]
        if not found:
            raise Unknown(f'There is no ISLAND {name} at its place in Natural Earth or in ISLANDS in tools/shapes.py.')
        result[name] = found
    return result


def closest(rings, box):
    near = [ring for ring in rings if overlap(bounds(ring), box)]
    coast = max(stitch(edges(near)), key=lambda ring: overlap(bounds(ring), box), default=[])
    if not coast or overlap(bounds(coast), box) <= 0.5:
        return []
    shore = edges([coast])
    return [ring for ring in near if any(edge in shore for edge in edges([ring]))]


def owners(borders):
    return {edge: code for code, rings in borders.items() for edge in edges(rings)}


def sphere(point):
    longitude, latitude = map(math.radians, point)
    return (EARTH * math.cos(latitude) * math.cos(longitude), EARTH * math.cos(latitude) * math.sin(longitude),
            EARTH * math.sin(latitude))


def center(rings):
    x = y = z = 0
    for ring in rings:
        points = [sphere(point) for point in ring]
        for (ax, ay, az), (bx, by, bz) in zip(points, points[1:] + points[:1]):
            x += az * by - ay * bz
            y += ax * bz - az * bx
            z += ay * bx - ax * by
    return math.degrees(math.atan2(y, x)), math.degrees(math.atan2(z, math.hypot(x, y)))


def project(point, middle):
    longitude, latitude = math.radians(point[0] - middle[0]), math.radians(point[1])
    origin = math.radians(middle[1])
    depth = math.sin(origin) * math.sin(latitude) + math.cos(origin) * math.cos(latitude) * math.cos(longitude)
    scale = EARTH * math.sqrt(2 / (1 + depth))
    return (scale * math.cos(latitude) * math.sin(longitude),
            scale * (math.cos(origin) * math.sin(latitude)
                     - math.sin(origin) * math.cos(latitude) * math.cos(longitude)))


class Part:
    def __init__(self, ring, middle):
        points = [project(point, middle) for point in ring]
        self.ring = ring
        self.area = area(points)
        self.box = bounds(points)


def join(a, b):
    return min(a[0], b[0]), min(a[1], b[1]), max(a[2], b[2]), max(a[3], b[3])


def overlap(a, b):
    west, south, east, north = max(a[0], b[0]), max(a[1], b[1]), min(a[2], b[2]), min(a[3], b[3])
    common = max(0, east - west) * max(0, north - south)
    return common / ((a[2] - a[0]) * (a[3] - a[1]) + (b[2] - b[0]) * (b[3] - b[1]) - common) if common else 0


def spread(box):
    return box[2] - box[0] + box[3] - box[1]


def extent(box):
    return max(box[2] - box[0], box[3] - box[1])


def main_parts(rings):
    largest = max(rings, key=lambda ring: abs(Part(ring, ring[0]).area))
    parts = sorted((Part(ring, center([largest])) for ring in rings), key=lambda part: -abs(part.area))
    chosen, box, land = [parts[0]], parts[0].box, abs(parts[0].area)
    remaining, changed = parts[1:], True
    while changed:
        changed = False
        for part in list(remaining):
            growth = spread(join(box, part.box)) / spread(box) - 1
            if abs(part.area) / land >= growth / 20:
                chosen.append(part)
                remaining.remove(part)
                box, land, changed = join(box, part.box), land + abs(part.area), True
    if land < 0.6 * sum(abs(part.area) for part in parts):
        chosen, box = parts, functools.reduce(join, (part.box for part in parts))
    return without_specks(chosen), extent(box)


def without_specks(parts):
    land = sum(abs(part.area) for part in parts)
    kept, covered = [], 0
    for part in sorted(parts, key=lambda part: -abs(part.area)):
        if covered < land * 0.998 or part.area < 0:
            kept.append(part)
        covered += abs(part.area)
    return kept


def arcs(ring, owner):
    size = len(ring)
    beyond = [owner.get((ring[(i + 1) % size], ring[i])) for i in range(size)]
    cuts = [i for i in range(size) if beyond[i] != beyond[i - 1]]
    if not cuts:
        start = ring.index(min(ring))
        return [(tuple(ring[start:] + ring[:start + 1]), beyond[0])]
    return [(tuple(ring[i % size] for i in range(a, b + 1)), beyond[a])
            for a, b in zip(cuts, cuts[1:] + [cuts[0] + size])]


def distance(point, a, b):
    along = [q - p for p, q in zip(a, b)]
    length = sum(value * value for value in along)
    share = sum((r - p) * value for p, r, value in zip(a, point, along)) / length if length else 0
    share = min(1, max(0, share))
    return math.dist(point, [p + share * value for p, value in zip(a, along)])


def simplify(points, tolerance):
    allowed = tolerance if isinstance(tolerance, list) else [tolerance] * len(points)
    places = [sphere(point) for point in points]
    keep, pending = {0, len(points) - 1}, [(0, len(points) - 1)]
    while pending:
        a, b = pending.pop()
        if b - a > 1:
            far, middle = max((distance(places[i], places[a], places[b]) / allowed[i], i) for i in range(a + 1, b))
            if far > 1:
                keep.add(middle)
                pending += (a, middle), (middle, b)
    return [points[i] for i in sorted(keep)]


def number(value):
    data = bytearray()
    while value > 127:
        data.append(value & 127 | 128)
        value >>= 7
    data.append(value)
    return bytes(data)


def signed(value):
    return number(value * 2 if value >= 0 else -value * 2 - 1)


def encode(points, coast, tolerance):
    shift = max(0, int(math.log2(math.degrees(tolerance / EARTH) / UNIT)))
    unit = UNIT * (1 << shift)
    grid = [(round(x / unit), round(y / unit)) for x, y in points]
    grid = [point for i, point in enumerate(grid) if i == 0 or point != grid[i - 1]]
    data, last = bytes([shift << 1 | coast]) + number(len(grid)), (0, 0)
    for point in grid:
        data += signed(point[0] - last[0]) + signed(point[1] - last[1])
        last = point
    return data


def length(points):
    places = [sphere(point) for point in points]
    return sum(map(math.dist, places, places[1:]))


def is_remote(code, ring):
    longitude, latitude = ring[0]
    return code == 'NO' and latitude > SVALBARD or code == 'US' and longitude > 0


def place(label, rings):
    boxes = [bounds(ring) for ring in rings]
    if any(west < label[0] < east and south < label[1] < north for west, south, east, north in boxes):
        return label
    west, south, east, north = boxes[0]
    return (west + east) / 2, (south + north) / 2


def silhouette(rings):
    parts = [[(math.radians(x), math.log(math.tan(math.radians(45 + y / 2)))) for x, y in ring] for ring in rings]
    west, south, east, north = bounds([point for part in parts for point in part])
    scale = 4 * GRID / max(east - west, north - south)
    left, top = 2 * GRID - (east + west) / 2 * scale, 2 * GRID + (north + south) / 2 * scale
    image = Image.new('L', (4 * GRID, 4 * GRID))
    for part in parts:
        ImageDraw.Draw(image).polygon([(left + x * scale, top - y * scale) for x, y in part], 255, 255)
    return list(image.resize((GRID, GRID), Image.Resampling.BOX).get_flattened_data())


def look_alikes(code, silhouettes):
    def overlap(other):
        pairs = list(zip(silhouettes[code], silhouettes[other]))
        return sum(map(min, pairs)) / sum(map(max, pairs))
    return sorted((other for other in silhouettes if other != code), key=overlap, reverse=True)[:8]


class Lines:
    def __init__(self, owner):
        self.owner = owner
        self.entries = {}

    def refer(self, rings, tolerance):
        data = number(len(rings))
        for ring in rings:
            pieces = arcs(ring, self.owner)
            data += number(len(pieces))
            for points, beyond in pieces:
                key = min(points, points[::-1])
                entry = self.entries.setdefault(key, [len(self.entries), beyond is None, math.inf])
                entry[2] = min(entry[2], tolerance(ring))
                data += number(entry[0] << 1 | (key != points))
        return data

    def encode(self, small):
        lines = [(points, coast, tolerance, small) for points, (_, coast, tolerance) in self.entries.items()]
        with Pool() as pool:
            return number(len(lines)) + b''.join(pool.starmap(encode_line, lines, 8))


def encode_line(points, coast, tolerance, small):
    finer = near(points, tolerance, small)
    return encode(simplify(points, finer), coast, min(finer))


def near(points, tolerance, small):
    reach = tolerance / 50 * 111
    close = [(sphere(spot), size) for spot, size in small if inside(spot, grow(bounds(points), reach))]
    return [min([tolerance, *(max(size / 250, math.dist(sphere(point), spot) / 50) for spot, size in close)])
            for point in points]


def island_size(ring):
    return extent(Part(ring, ring[0]).box)


def fills(land, size):
    return land / size ** 2 > 0.01


class Map:
    def __init__(self):
        self.codes = read_codes()
        borders, self.labels = read_borders('ne_10m_admin_0_countries')
        correct(borders, self.labels)
        del borders['AQ']
        self.borders = {code: stitch(edges(map(unroll, rings))) for code, rings in borders.items()}
        atlas = Atlas()
        spots = find_spots(atlas)
        small = [grow(bounds(spot), 0.3) for _, spot in spots.values() if extent(bounds(spot)) * 111 < DETAILED]
        land = Land(small + [around_atoll(ring) for code in ATOLLS for ring in self.borders[code]])
        for code, name in OUTLINES.items():
            refine(self.borders, code, read_outline(name))
        for code in COASTS:
            refine_coast(self.borders, code, land.continents)
        refine_islands(self.borders, land)
        self.islands = find_islands(self.borders, self.codes, land, spots)
        self.listed = {}
        for rings in self.islands.values():
            size = island_size([point for ring in rings for point in ring])
            self.listed.update((id(ring), min(size, self.listed.get(id(ring), size))) for ring in rings)

        self.main, self.sizes, self.remote = {}, {}, {}
        for code in self.codes:
            parts, self.sizes[code] = main_parts([ring for ring in self.borders[code] if not is_remote(code, ring)])
            self.main[code] = [part.ring for part in parts]
            chosen = set(map(id, self.main[code]))
            self.remote[code] = self.shown([ring for ring in self.borders[code] if id(ring) not in chosen])
        self.territories = self.shown([ring for code in self.borders if code not in self.codes
                                       for ring in self.borders[code]])
        self.small = []
        for groups, limit in (self.islands, DETAILED), (self.main, SMALL):
            for rings in groups.values():
                points = [point for ring in rings for point in ring]
                if (size := island_size(points)) < limit:
                    self.small.append((midpoint(points), size))
        for sort, name, _ in read_places():
            if sort == 'SEA' or name in LAGOONS:
                sea = [ring for ring in atlas.lines(sort, name) if area(ring) > 0]
                if (size := island_size([point for ring in sea for point in ring])) < SMALL_SEA:
                    self.small += [(corner, size) for ring in sea for corner in simplify(ring, size / 20)]

    def shown(self, rings):
        return [ring for ring in rings if id(ring) in self.listed or island_size(ring) >= SMALLEST_ISLAND]

    def tolerance(self, ring):
        size = self.listed.get(id(ring), math.inf)
        return min(12, max(1, island_size(ring) / (20 if abs(ring[0][1]) > FAR else 40)),
                   size / (500 if size < DETAILED else 250))

    def refer(self, countries, rings):
        order = ([id(ring) for code in countries for ring in self.main[code] + self.remote[code]]
                 + list(map(id, self.territories)))
        return number(len(rings)) + b''.join(number(order.index(id(ring))) for ring in rings)


def country_tolerance(size, clear):
    return min(size / 1000 * min(2, max(1, size / 400)), math.inf if clear else NARROW)


def main():
    world = Map()
    owner = owners(world.borders)
    lines = Lines(owner)
    data = lines.refer(world.territories, world.tolerance)
    silhouettes = {}
    records = {}
    for code, rings in world.main.items():
        size = world.sizes[code]
        pieces = [piece for ring in rings for piece in arcs(ring, owner)]
        outline = sum(length(points) for points, _ in pieces)
        coast = sum(length(points) for points, beyond in pieces if beyond is None)
        land = sum(Part(ring, rings[0][0]).area for ring in rings)
        clear = sum(len(points) for points, _ in pieces) >= 15 and fills(land, size)
        shore = clear and 0.35 < coast / outline < 0.95
        if clear:
            silhouettes[code] = silhouette(rings)
        positions = *center(rings), *place(*unroll([world.labels[code]]), rings)
        records[code] = (struct.pack('>4hB', *(round(x * 100) for x in positions), clear | shore << 1),
                         lines.refer(rings, lambda ring: min(country_tolerance(size, clear), world.tolerance(ring)))
                         + lines.refer(world.remote[code], world.tolerance))
    for code, (position, rings) in records.items():
        alike = look_alikes(code, silhouettes) if code in silhouettes else []
        data += code.encode() + position + bytes(map(world.codes.index, alike)) + rings
    return [lines.encode(world.small) + data]


if __name__ == '__main__':
    make(main, ['shapes.bin'], LAND)
