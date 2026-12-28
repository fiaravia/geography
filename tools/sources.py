"""Downloads and reads the open maps."""
import functools
import json
import math
import shutil
import struct
import time
import unicodedata
import urllib.request
import zipfile
from collections import defaultdict

from lists import ROOT, Unknown

SOURCES = ROOT / 'sources'
BORDERS_URL = 'https://naciscdn.org/naturalearth/10m/'
OUTLINES_URL = 'https://www.geoboundaries.org/api/current/gbOpen/{}/{}/'
COASTS_URL = 'https://osmdata.openstreetmap.de/download/'
COASTS = 'simplified-land-polygons-complete-3857'
DETAILED_COASTS = 'land-polygons-complete-4326'
REGIONS_URL = 'https://storage.googleapis.com/teow2016/Ecoregions2017.zip'
SPOTS_URL = 'https://nominatim.openstreetmap.org/lookup?format=geojson&polygon_geojson=1&osm_ids='

BERING_STRAIT = -169
MERCATOR_RADIUS = 6378137

NAMES = {
    'Nile': ['Nile', 'White Nile'], 'Blue Nile': ['Blue Nile'], 'Yangtze': ['Yangtze', 'Jinsha', 'Tongtian'],
    'Yellow River': ['Yellow'], 'Congo': ['Congo', 'Lualaba'], 'Brahmaputra': ['Brahmaputra', 'Yarlung'],
    'Syr Darya': ['Syr Dar'], 'Volta': ['Volta', 'White Volta', 'Black Volta'], 'Paraná': ['Paraná', 'Paraná River'],
    'Paraguay': ['Paraná River'], 'Rio Grande': ['Rio Grande'], 'Aral Sea': ['North Aral', 'South Aral'],
    'Lake Eyre': ['Eyre North', 'Eyre South'],
    'Mediterranean Sea': ['Mediterranean', 'Adriatic', 'Aegean', 'Ionian', 'Tyrrhenian', 'Ligurian', 'Balearic',
                          'Alboran', 'Sea of Crete', 'Gulf of Lion', 'Gulf of Gabès', 'Gulf of Sidra'],
    'Baltic Sea': ['Baltic', 'Gulf of Bothnia', 'Gulf of Finland', 'Gulf of Riga'],
    'South China Sea': ['South China', 'Gulf of Tonkin'], 'Red Sea': ['Red', 'Gulf of Suez', 'Gulf of Aqaba'],
    'Caribbean Sea': ['Caribbean', 'Gulf of Honduras'], 'Gulf of Mexico': ['Gulf of Mexico', 'Bay of Campeche'],
    'Hudson Bay': ['Hudson Bay', 'James Bay'], 'Apennines': ['Appennino Ligure'], 'Hoggar Mountains': ['Ahag'],
    'Southern Alps': ['SOUTHERN ALPS'], 'Andaman Sea': ['Andaman', 'Gulf of Martaban'],
    'Gulf of Guinea': ['Gulf of Guinea', 'Bight of Benin', 'Bight of Biafra'], 'Jubba': ['Jubba', 'Genale'],
    'Drin': ['Drin', 'Crni Drim'], 'Gulf of Oman': ['Gulf of Oman'],
    'Bering Sea': ['Bering', 'Bristol Bay', 'Norton Sound', 'Karaginsky Gulf', 'Kamchatka Gulf', 'Gulf of Anadyr'],
    'Yenisei': ['Yenisey'], 'Lagoon Mirim': ['Lagoa Mirim'], 'Chittagong': ['Chattogram'], 'Gomel': ['Homyel'],
    'Ghent': ['Gent'], 'Limassol': ['Lemesos'], 'Copenhagen': ['København'], 'Patras': ['Patra'],
    'Heraklion': ['Iraklio'], 'New Delhi': ['Delhi'], 'Erbil': ['Irbil'], 'Aqaba': ['Al Aqabah'],
    'Karaganda': ['Qaraghandy'], 'South Tarawa': ['Tarawa'], 'Luang Prabang': ['Louangphrabang'],
    'Tripoli': ['Tripoli', 'Tarabulus'], 'Hebron': ['Al Khalil'], 'Mecca': ['Makkah'], 'Kismayo': ['Kismaayo'],
    'Gothenburg': ['Göteborg'], 'Al Ain': ['Al Ayn'], 'Taiz': ['Taizz']}

SPOTS = {
    'Moa': ['R4135066'], 'Cavalla': ['R2778904'], 'Mono': ['R1205202'], 'Bahr el Ghazal': ['R2779996'],
    'Komati': ['R1185388'], 'Vardar': ['R5896030'], 'Sangha': ['R2396880'], 'Geba': ['R4228635'],
    'Rusizi': ['R1213500'], 'Neman': ['R189775'], 'Lempa': ['R9405428'], 'Manas': ['R11295007'],
    'Sankosh': ['R9521061'], 'Benito': ['R9214810'], 'Cacheu': ['R5582255'], 'Gambia': ['R5246990'],
    'Comoé': ['R2780170'], 'Ubangi': ['R2246090'], 'Sobat': ['R9724933', 'R3307580'], 'Aras': ['R3102817'],
    'Drin': ['R6162905'], 'Lake Chilwa': ['R4656098'], 'Curonian Lagoon': ['R7546467'], 'Lake Ilopango': ['R3553081'],
    'Levantine Sea': ['R16487222'], 'Gulf of Bahrain': ['R13279627'],
    'Gulf of Oman': [[(59.8, 22.6), (61, 25.3), (61.9, 25.2)]],
    'Gulf of Fonseca': [[(-87.9, 13.15), (-87.95, 13.5), (-87.3, 13.5), (-87.2, 12.9), (-87.69, 12.91)]],
    'Shark Bay': [[(113.41, -24.45), (113.7, -24.7), (114.4, -25.8), (114.3, -26.6), (113.7, -26.75), (113.16, -26.15),
                   (112.97, -25.48), (113.07, -25.27), (113.15, -24.74)]]}

AREAS = {'Colorado': (-118, 30, -105, 42), 'Mackenzie': (-140, 60, -110, 72), 'Paraná': (-61, -35, -50, -18.5),
         'Paraguay': (-59, -27.5, -55, -14), 'Chari': (14.4, 7, 20, 13.5), 'Flores': (119, -10, 124, -7.5),
         'Prince Edward Island': (-66, 45, -60, 48)}

LAYERS = {'RIVER': ['ne_10m_rivers_lake_centerlines'], 'LAKE': ['ne_10m_lakes'],
          'SEA': ['ne_10m_geography_marine_polys'], 'MOUNTAINS': ['ne_10m_geography_regions_polys'],
          'DESERT': ['ne_10m_geography_regions_polys'],
          'ISLAND': ['ne_10m_geography_regions_polys', 'ne_10m_geography_regions_points'],
          'Lake Chad': ['ne_10m_lakes_historic']}

KINDS = {'the', 'lake', 'river', 'sea', 'mountains', 'mts', 'desert', 'island', 'islands'}


def fetch(path, url):
    if not path.exists():
        path.parent.mkdir(parents=True, exist_ok=True)
        request = urllib.request.Request(url, headers={'User-Agent': 'map-data-tool/1.0'})
        with urllib.request.urlopen(request) as answer, open(path, 'wb') as file:
            shutil.copyfileobj(answer, file)
    return path


def read_parts(shapes):
    position = 100
    while position < len(shapes):
        end = position + 8 + 2 * struct.unpack('>i', shapes[position + 4:position + 8])[0]
        kind, = struct.unpack('<i', shapes[position + 8:position + 12])
        parts = []
        if kind == 1:
            parts = [[struct.unpack('<dd', shapes[position + 12:position + 28])]]
        elif kind:
            count, total = struct.unpack('<ii', shapes[position + 44:position + 52])
            first = position + 52 + 4 * count
            starts = [*struct.unpack(f'<{count}i', shapes[position + 52:first]), total]
            points = list(struct.iter_unpack('<dd', shapes[first:first + 16 * total]))
            parts = [points[a:b] for a, b in zip(starts, starts[1:])]
        yield parts
        position = end


def read_table(table):
    count, record, width = struct.unpack('<IHH', table[4:12])
    fields, offset = {}, 1
    for start in range(32, record - 1, 32):
        title = table[start:start + 11].split(b'\0')[0].decode().lower()
        fields[title] = offset, offset + table[start + 16]
        offset += table[start + 16]
    for row in range(record, record + count * width, width):
        yield {title: table[row + a:row + b].decode(errors='replace').strip('\0 ') for title, (a, b) in fields.items()}


def read_layer(name, folder='cultural'):
    with zipfile.ZipFile(fetch(SOURCES / f'borders/{name}.zip', f'{BORDERS_URL}{folder}/{name}.zip')) as archive:
        table, shapes = (archive.read(name + suffix) for suffix in ('.dbf', '.shp'))
    yield from zip(read_table(table), read_parts(shapes))


@functools.cache
def read_spot(code):
    path = SOURCES / f'spots/{code}.geojson'
    if not path.exists():
        time.sleep(1)
    (_, parts), = read_shapes(fetch(path, SPOTS_URL + code))
    return parts


def read_regions(names):
    result = {}
    path = fetch(SOURCES / 'deserts/Ecoregions2017.zip', REGIONS_URL)
    with zipfile.ZipFile(path) as archive, archive.open('Ecoregions2017.shp') as file:
        start = file.read(100)
        for fields in read_table(archive.read('Ecoregions2017.dbf')):
            head = file.read(8)
            shape = file.read(2 * struct.unpack('>i', head[4:])[0])
            if fields['eco_name'] in names:
                result[fields['eco_name']] = [ring for ring in next(read_parts(start + head + shape)) if area(ring) > 0]
    return result


def read_outline(name):
    return [ring for rings in read_areas(name, 'outlines', 'ADM0', 'gjDownloadURL') for ring in rings]


def read_areas(name, folder, level, link):
    path = SOURCES / f'{folder}/{name}.geojson'
    if not path.exists():
        with urllib.request.urlopen(OUTLINES_URL.format(name, level)) as answer:
            fetch(path, json.load(answer)[link])
    for _, rings in read_shapes(path):
        yield rings


def read_shapes(path):
    for feature in json.loads(path.read_text(encoding='utf-8'))['features']:
        kind, parts = feature['geometry']['type'], feature['geometry']['coordinates']
        result = []
        for part in parts if kind.startswith('Multi') else [parts]:
            if kind.endswith('LineString'):
                result.append(unroll([tuple(point[:2]) for point in part]))
                continue
            for i, points in enumerate(part):
                ring = [tuple(point[:2]) for point in points[:-1]]
                result.append(unroll(ring if (area(ring) > 0) == (i == 0) else ring[::-1]))
        yield feature['properties'], result


def read_islands(is_wanted):
    path = fetch(SOURCES / f'coasts/{DETAILED_COASTS}.zip', f'{COASTS_URL}{DETAILED_COASTS}.zip')
    with zipfile.ZipFile(path) as archive, archive.open(f'{DETAILED_COASTS}/land_polygons.shp') as file:
        start = file.read(100)
        while head := file.read(8):
            shape = file.read(2 * struct.unpack('>i', head[4:])[0])
            west, south, east, north = struct.unpack('<4d', shape[4:36])
            if is_wanted(midpoint(unroll([(west, south), (east, north)]))):
                outside, *_ = next(read_parts(start + head + shape))
                yield unroll(outside[:-1])


class Land:
    def __init__(self, detailed):
        path = fetch(SOURCES / f'coasts/{COASTS}.zip', f'{COASTS_URL}{COASTS}.zip')
        with zipfile.ZipFile(path) as archive:
            shapes = archive.read(f'{COASTS}/simplified_land_polygons.shp')
        rings = [unroll([(math.degrees(x / MERCATOR_RADIUS), math.degrees(math.atan(math.sinh(y / MERCATOR_RADIUS))))
                         for x, y in outside[:-1]]) for outside, *_ in read_parts(shapes)]
        self.continents = sorted(rings, key=area)[-4:]
        boxes = defaultdict(list)
        for box in detailed:
            for square in squares(box):
                boxes[square].append(box)

        def is_detailed(point):
            return any(inside(point, box) for box in boxes.get(tuple(map(math.floor, point)), ()))

        rings = [*(ring for ring in rings if not is_detailed(midpoint(ring))), *read_islands(is_detailed)]
        cut = [ring for ring in rings if 180 in bounds(ring)[::2]]
        self.squares = defaultdict(list)
        for ring in [ring for ring in rings if ring not in cut] + stitch(edges(cut)):
            self.squares[tuple(map(math.floor, midpoint(ring)))].append(ring)

    def within(self, box):
        return [ring for square in squares(box) for ring in self.squares.get(square, ()) if inside(midpoint(ring), box)]

    def at(self, point):
        near = self.within(grow((*point, *point), 2))
        around = [ring for ring in near if contains(ring, point)]
        return min(around, key=lambda ring: abs(area(ring))) if around else \
            min(near, key=lambda ring: min(math.dist(point, other) for other in ring))


class Atlas:
    def __init__(self):
        self.layers = {}

    def read(self, layer):
        if layer not in self.layers:
            self.layers[layer] = [(fields, unroll(part)) for fields, parts in read_layer(layer, 'physical')
                                  for part in parts if part]
        return self.layers[layer]

    def find(self, sort, name):
        wanted = {simple(each) for each in NAMES.get(name, [name])}
        for layer in LAYERS.get(name, LAYERS[sort]):
            found = [i for i, (fields, part) in enumerate(self.read(layer))
                     if wanted & {simple(fields['name_en']), simple(fields['name'])} and fits(sort, fields)
                     and (name not in AREAS or inside(bounds(part)[:2], AREAS[name])
                          and inside(bounds(part)[2:], AREAS[name]))]
            if found:
                return layer, found
        other = {'ISLAND': 'ISLANDS in tools/shapes.py a point on it',
                 'DESERT': 'DESERTS in tools/areas.py what it is made of',
                 'MOUNTAINS': 'RANGES in tools/areas.py some corners around it'}
        raise Unknown(f'Natural Earth has no {sort} {name}. NAMES in tools/sources.py can tell what it is called '
                      f'there, or {other.get(sort, "SPOTS its number in OpenStreetMap")}.')

    def lines(self, sort, name):
        parts = [part for spot in SPOTS.get(name, ())
                 for part in (read_spot(spot) if isinstance(spot, str) else [spot])]
        if not parts or name in NAMES:
            layer, found = self.find(sort, name)
            parts += [self.read(layer)[i][1] for i in found]
        return parts


def fits(sort, fields):
    kind = fields['featurecla'].lower()
    return {'MOUNTAINS': kind == 'range/mtn' or 'highlands' in fields['name_en'].lower(),
            'DESERT': kind in ('desert', 'plateau'), 'ISLAND': 'island' in kind}.get(sort, True)


def simple(name):
    plain = ''.join(c for c in unicodedata.normalize('NFD', name.lower()) if not unicodedata.combining(c))
    words = ''.join(c if c.isalnum() else ' ' for c in plain.replace("'", '').replace('ʻ', '')).split()
    return ''.join('st' if word == 'saint' else word for word in words if word not in KINDS)


def unroll(ring):
    west, _, east, _ = bounds(ring)
    shift = 360 if (west + east) / 2 < BERING_STRAIT else 0
    return [(180, round(y, 2)) if abs(abs(x) - 180) < 1e-6 else (x + shift, y) for x, y in ring]


def area(ring):
    return sum(bx * ay - ax * by for (ax, ay), (bx, by) in zip(ring, ring[1:] + ring[:1])) / 2


def edges(rings):
    return dict.fromkeys((a, b) for ring in rings for a, b in zip(ring, ring[1:] + ring[:1]) if a != b)


def stitch(pairs):
    following = defaultdict(list)
    for a, b in pairs:
        if (b, a) not in pairs:
            following[a].append(b)
    rings = []
    while following:
        start = point = next(iter(following))
        ring = []
        while True:
            ring.append(point)
            options = following[point]
            following_point = options.pop()
            if not options:
                del following[point]
            point = following_point
            if point == start:
                break
        rings.append(ring)
    return rings


def bounds(points):
    xs, ys = zip(*points)
    return min(xs), min(ys), max(xs), max(ys)


def midpoint(ring):
    west, south, east, north = bounds(ring)
    return (west + east) / 2, (south + north) / 2


def grow(box, margin):
    return box[0] - margin, box[1] - margin, box[2] + margin, box[3] + margin


def squares(box):
    west, south, east, north = map(math.floor, box)
    return [(x, y) for x in range(west, east + 1) for y in range(south, north + 1)]


def inside(point, box):
    return box[0] <= point[0] <= box[2] and box[1] <= point[1] <= box[3]


def contains(ring, point):
    x, y = point
    result = False
    for (x1, y1), (x2, y2) in zip(ring, ring[1:] + ring[:1]):
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
            result = not result
    return result
