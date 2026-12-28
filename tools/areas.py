"""Draws the outlines of deserts and mountain ranges."""
import io
import math
from typing import NamedTuple

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageMath

from lists import Unknown
from shapes import Part, encode, extent, number, outlines, simplify
from sources import SOURCES, area, bounds, fetch, grow, read_regions, read_spot


class Desert(NamedTuple):
    regions: tuple = ()
    country: str = None
    height: int = None
    reach: float = None
    spots: tuple = ()
    rivers: tuple = ()
    without: tuple = ()


class Range(NamedTuple):
    outline: bool = True
    corners: tuple = ()
    box: tuple = None
    without: tuple = ()
    steep: float = 0.3
    height: int = 0
    reach: float = None
    least: float = 0.05


DESERTS = {
    'Sahara': Desert(('North Saharan Xeric Steppe and Woodland', 'West Sahara desert', 'East Sahara Desert',
                      'South Sahara desert', 'Saharan Atlantic coastal desert', 'West Saharan montane xeric woodlands',
                      'Saharan halophytics', 'Tibesti-Jebel Uweinat montane xeric woodlands', 'Red Sea coastal desert',
                      'Nile Delta flooded savanna')),
    'Gobi': Desert(('Alashan Plateau semi-desert', 'Eastern Gobi desert steppe', 'Gobi Lakes Valley desert steppe')),
    'Kalahari': Desert(('Kalahari xeric savanna',)),
    'Namib': Desert(('Namib Desert', 'Kaokoveld desert', 'Namaqualand-Richtersveld steppe')),
    'Atacama': Desert(('Atacama desert',)),
    "Rub' al Khali": Desert(spots=('R12037787',)),
    'Syrian Desert': Desert(('Mesopotamian shrub desert', 'North Arabian desert'), reach=1, rivers=('Euphrates',)),
    'An Nafud': Desert(spots=('R10827665',)),
    'Karakum': Desert(('Central Asian southern desert', 'Badghyz and Karabil semi-desert'), reach=0.8,
                      rivers=('Amu Darya',)),
    'Kyzylkum': Desert(('Central Asian southern desert', 'Central Asian northern desert'), reach=0.5,
                       rivers=('Amu Darya', 'Syr Darya')),
    'Taklamakan': Desert(spots=('R8864760',)),
    'Thar Desert': Desert(('Thar desert',)),
    'Great Sandy Desert': Desert(('Great Sandy-Tanami desert',), reach=1),
    'Great Victoria Desert': Desert(('Great Victoria desert',)),
    'Gibson Desert': Desert(('Gibson desert',)),
    'Simpson Desert': Desert(spots=('W168949121',)),
    'Sonoran Desert': Desert(('Sonoran desert',)),
    'Chihuahuan Desert': Desert(('Chihuahuan desert',)),
    'Negev': Desert(country='IL', reach=0.1),
    'Dasht-e Lut': Desert(height=1100, reach=0.1, spots=('R8838245',)),
    'Danakil Desert': Desert(('Djibouti xeric shrublands', 'Eritrean coastal desert'), reach=0.4),
    'Ténéré': Desert(('South Sahara desert', 'East Sahara Desert'), reach=0, spots=('R8186637',)),
    'Patagonian Desert': Desert(('Patagonian steppe',), without=('FK',))}

RANGES = {
    'Alps': Range(corners=((6.6, 43.75), (7.5, 43.72), (8.35, 44.25), (8.35, 44.45), (7.2, 44.7)), reach=0.3),
    'Himalayas': Range(corners=((73.3, 34), (73.3, 35.2), (74.1, 35.8), (74.7, 35.75), (76.4, 34.8), (78.5, 33),
                                (75.8, 32.4), (74.2, 33.2)), without=('Karakoram',), reach=0.3),
    'Karakoram': Range(False, ((73.8, 36.5), (74.6, 37.05), (75.8, 36.95), (77, 36.2), (78.3, 35.5), (79, 34.4),
                               (78.2, 33.9), (77.2, 34.6), (76, 35.1), (74.9, 35.75), (74.1, 35.8)), reach=0.2),
    'Hindu Kush': Range(without=('Karakoram', 'Himalayas')),
    'Tian Shan': Range(corners=((69.3, 41.2), (70, 42.3), (71.5, 43), (73.5, 43), (73.5, 41), (70, 40.8)),
                       box=(68.8, 40.45, 96, 43.9)),
    'Kunlun Mountains': Range(corners=((75.2, 38.9), (76.2, 38.7), (77.4, 37.6), (79.5, 36.7), (79.5, 35.7),
                                       (77.8, 36.3), (76.2, 37.2), (75.1, 38.2)), reach=0.4),
    'Pamir Mountains': Range(False, ((70.35, 38.95), (71.2, 39.2), (72.2, 39.5), (73.2, 39.7), (73.9, 39.65),
                                     (74.8, 39.35), (75.35, 38.95), (75.6, 38.4), (75.35, 37.8), (75.3, 37.2),
                                     (74.8, 37), (73.9, 36.95), (73.2, 36.88), (72.5, 36.8), (71.7, 36.68), (71.5, 37),
                                     (71.5, 37.5), (71.45, 37.95), (71.25, 38.3), (70.8, 38.45), (70.4, 38.35),
                                     (70.1, 38.6)), reach=0.1),
    'Pyrenees': Range(reach=0.35),
    'Apennines': Range(corners=((15.5, 40.4), (16.3, 40.3), (16.9, 39.2), (16.6, 38.4), (16.1, 37.9), (15.6, 38),
                                (15.9, 38.9), (15.7, 39.8)), reach=0.35),
    'Balkan Mountains': Range(steep=0.45),
    'Scandinavian Mountains': Range(corners=((12.8, 67.8), (15, 69.3), (18, 70.1), (20.5, 70.3), (22, 70), (20, 69),
                                             (17, 68), (15, 67.2)), reach=0.8),
    'Atlas Mountains': Range(steep=0.9),
    'Tibesti Mountains': Range(steep=0.5, height=800),
    'Brooks Range': Range(steep=0.5),
    'Sierra Madre Occidental': Range(reach=0.6),
    'Ural Mountains': Range(corners=((57, 52.5), (60, 52.5), (59.5, 48.6), (58, 48.6))),
    'Carpathian Mountains': Range(reach=0.3),
    'Hoggar Mountains': Range(steep=0.38),
    'Great Dividing Range': Range(steep=0.5),
    'Southern Alps': Range(reach=0.3),
    'Appalachian Mountains': Range(steep=0.5),
    'Zagros Mountains': Range(corners=((43.7, 37.8), (44.5, 37.8), (45.2, 37.3), (46.5, 35.6), (45.4, 34.9),
                                       (44.3, 36.2), (43.3, 37.2)), reach=0.8),
    'Elburz Mountains': Range(reach=0.5),
    'Taurus Mountains': Range(corners=((29.1, 36.3), (29.5, 37.2), (30.3, 38.1), (31.6, 37.9), (33, 37.5), (34.5, 37.9),
                                       (35.6, 38.5), (37.5, 38.5), (40, 38.8), (42.5, 38.5), (42.6, 37.7), (40.5, 38),
                                       (38, 37.7), (36.6, 37.3), (35.3, 37), (34, 36.4), (32.5, 36), (30.8, 36.7),
                                       (30.3, 36.2)), reach=0.35),
    'Western Ghats': Range(steep=0.4),
    'Annamite Range': Range(False, ((103.6, 19.8), (104.6, 19.6), (105.6, 18.7), (106.6, 17.4), (107.9, 16.2),
                                    (108.9, 15.2), (109.4, 13.5), (109.2, 11.8), (108.2, 11.2), (107.3, 11.5),
                                    (107.4, 12.6), (107.2, 14.2), (106.2, 15.6), (105.6, 16.9), (104.6, 18),
                                    (103.5, 18.9)), reach=0.3),
    'Jura Mountains': Range(corners=((5.35, 45.7), (5.9, 45.75), (5.95, 46.2), (5.4, 46.2)), steep=0.5, height=450,
                            reach=0.25),
    'Vosges': Range(False, ((6.45, 47.95), (6.7, 47.75), (7.05, 47.72), (7.2, 47.85), (7.35, 48.3), (7.5, 48.75),
                            (7.2, 48.8), (7, 48.55), (6.6, 48.3), (6.4, 48.1)), height=400),
    'Verkhoyansk Range': Range(steep=0.6, reach=1),
    'Tatra Mountains': Range(False, ((19.6, 49.33), (20.45, 49.33), (20.45, 49.07), (19.6, 49.07)), height=1050),
    'Guinea Highlands': Range(False, ((-11.7, 9.7), (-7, 9.8), (-6.9, 7), (-9.5, 7.2), (-11.3, 8.4)), height=550),
    'Mount Kenya': Range(False, ((36.9, 0.25), (37.8, 0.25), (37.8, -0.5), (36.9, -0.5)), height=2300),
    'Lebombo Mountains': Range(False, ((32.15, -27.85), (31.95, -27.4), (31.93, -26.8), (31.83, -26.3), (31.86, -25.9),
                                       (31.95, -25.6), (31.95, -24.6), (31.8, -24.15), (31.65, -23.85), (31.45, -23.3),
                                       (31.6, -23.2), (31.75, -23.65), (31.95, -23.95), (32.07, -24.5), (32.08, -25.5),
                                       (32.2, -25.9), (32.17, -26.6), (32.15, -27.1), (32.35, -27.85))),
    'Ardennes': Range(False, ((4, 50.15), (5.3, 50.55), (6.1, 50.75), (6.45, 50.4), (6.2, 49.8), (5, 49.6),
                              (4.2, 49.85)), height=330),
    'Šar Mountains': Range(False, ((21.33, 42.2), (21.2, 42.26), (21.05, 42.22), (20.92, 42.27), (20.8, 42.23),
                                   (20.6, 42.2), (20.45, 42.12), (20.55, 41.98), (20.68, 41.85), (20.8, 41.78),
                                   (20.95, 41.9), (21.1, 42.05), (21.35, 42.15)), height=1100),
    'Troodos Mountains': Range(False, ((32.35, 35.1), (32.6, 35.15), (33.2, 35.05), (33.45, 34.85), (33.1, 34.75),
                                       (32.6, 34.72), (32.4, 34.9)), height=350),
    'Blue Mountains': Range(False, ((-76.8, 18.28), (-76.4, 18.25), (-76.2, 18), (-76.25, 17.87), (-76.6, 17.87),
                                    (-76.76, 17.98), (-76.76, 18.15)), height=200),
    'Maya Mountains': Range(steep=0.6),
    'Talamanca Mountains': Range(False, ((-84.3, 9.9), (-83.9, 10), (-83.2, 9.95), (-82, 9.2), (-82.2, 8.5),
                                         (-82.9, 8.4), (-84.3, 9.3)), height=600),
    'Guiana Highlands': Range(height=500, least=0.02)}

URL = 'https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{}/{}/{}.png'
TILE = 256
WORLD = [700, 2200]
SHARES = [0.36, 0.74]

WORLD_ZOOM = 3
WORLD_DETAIL = 12
SMALLEST = 150
ROUGH = 70


def spot(point, size):
    longitude, latitude = point
    return (longitude + 180) / 360 * size, (0.5 - math.asinh(math.tan(math.radians(latitude))) / math.tau) * size


def degrees(x, y, size):
    return x / size * 360 - 180, math.degrees(math.atan(math.sinh(math.tau * (0.5 - y / size))))


def read_heights(zoom, left, top, right, bottom):
    count = 2 ** zoom
    image = Image.new('RGB', ((right - left) * TILE, (bottom - top) * TILE))
    for x in range(left, right):
        for y in range(top, bottom):
            tile = fetch(SOURCES / f'heights/{zoom}_{x % count}_{y}.png', URL.format(zoom, x % count, y)).read_bytes()
            image.paste(Image.open(io.BytesIO(tile)).convert('RGB'), ((x - left) * TILE, (y - top) * TILE))
    red, green, blue = (band.convert('F') for band in image.split())
    return ImageMath.lambda_eval(lambda bands: bands['r'] * 256 + bands['g'] + bands['b'] / 256 - 32768,
                                 r=red, g=green, b=blue)


def smooth(heights, factor):
    size = [max(1, round(side / factor)) for side in heights.size]
    return heights.resize(size, Image.Resampling.BOX).resize(heights.size, Image.Resampling.BICUBIC)


def layer(heights, lowest, place, detail, smallest):
    above = ImageMath.lambda_eval(lambda images: images['convert']((images['heights'] >= lowest) * 255, 'L'),
                                  heights=heights)
    rings = []
    for ring in outlines(above):
        points = [place(x, y) for x, y in ring]
        if extent(Part(points, points[0]).box) > smallest:
            rings.append(encode(simplify(points + points[:1], detail), 0, detail))
    return number(len(rings)) + b''.join(rings)


def world_layers():
    heights = read_heights(WORLD_ZOOM, 0, 0, 2 ** WORLD_ZOOM, 2 ** WORLD_ZOOM)
    size = 2 * heights.width
    heights = smooth(heights.resize((size, size), Image.Resampling.BICUBIC), 3).crop((0, 0, size, round(0.72 * size)))

    def place(x, y):
        longitude, latitude = degrees(x, y, size)
        return longitude + (360 if longitude < -169 else 0), latitude
    return b''.join(layer(heights, lowest, place, WORLD_DETAIL, SMALLEST) for lowest in WORLD)


def range_layers(rings):
    west, south, east, north = bounds([point for ring in rings for point in ring])
    zoom = round(math.log2(360 / max(east - west, north - south))) + 1
    size = 2 ** zoom * TILE
    left, top = (int(value) // TILE for value in spot((west, north), size))
    right, bottom = (int(value) // TILE + 1 for value in spot((east, south), size))
    corners = [*spot((west, north), size), *spot((east, south), size)]
    heights = smooth(read_heights(zoom, left, top, right, bottom),
                     max(corners[2] - corners[0], corners[3] - corners[1]) / ROUGH)

    inside = Image.new('L', heights.size)
    for ring in rings:
        points = [(x - left * TILE, y - top * TILE) for x, y in (spot(point, size) for point in ring)]
        ImageDraw.Draw(inside).polygon(points, 255)
    highest = max(heights.getextrema()[1], 1)
    shades = ImageMath.lambda_eval(lambda images: images['convert'](images['heights'] * 255 / highest, 'L'),
                                   heights=heights).histogram(inside)
    wide = inside.filter(ImageFilter.MaxFilter(9))
    heights.paste(-32768, mask=wide.point(lambda value: 255 - value))
    width = extent(Part(rings[0], rings[0][0]).box)

    def place(x, y):
        return degrees(x + left * TILE, y + top * TILE, size)
    data, total = b'', sum(shades)
    for share in SHARES:
        lowest = next(i for i in range(256) if sum(shades[:i + 1]) > share * total) * highest / 255
        data += layer(heights, lowest, place, width / 170, width / 22)
    return data


class Grid:
    def __init__(self, box):
        west, south, east, north = box
        (left, top), (right, bottom) = spot((west, north), 1), spot((east, south), 1)
        self.zoom = math.ceil(math.log2(500 / TILE / max(right - left, bottom - top)))
        self.world = TILE * 2 ** self.zoom
        self.left, self.top = int(left * self.world) - 20, int(top * self.world) - 20
        self.size = int(right * self.world) + 20 - self.left, int(bottom * self.world) + 20 - self.top
        self.longest = max(self.size)
        self.box = (*degrees(self.left, self.top + self.size[1], self.world),
                    *degrees(self.left + self.size[0], self.top, self.world))
        self.dot = 40075 / self.world * math.cos(math.radians((south + north) / 2))

    def place(self, line):
        return [(x - self.left, y - self.top) for x, y in (spot(point, self.world) for point in line)]

    def fill(self, rings):
        image = Image.new('L', self.size)
        for ring in rings:
            ImageDraw.Draw(image).polygon(self.place(ring), 255)
        return image

    def near(self, image, reach):
        return image.filter(ImageFilter.GaussianBlur(reach / 720 * self.world)).point(lambda value: 255 * (value > 6))

    def heights(self):
        left, top, right, bottom = (self.left // TILE, self.top // TILE, (self.left + self.size[0]) // TILE + 1,
                                    (self.top + self.size[1]) // TILE + 1)
        x, y = self.left - left * TILE, self.top - top * TILE
        return read_heights(self.zoom, left, top, right, bottom).crop((x, y, x + self.size[0], y + self.size[1]))

    def between(self, lowest, highest):
        return ImageMath.lambda_eval(
            lambda images: images['convert']((images['heights'] >= lowest) * (images['heights'] < highest) * 255, 'L'),
            heights=self.heights())

    def rugged(self, inside, share):
        heights = self.heights()
        highest = heights.getextrema()[1]
        ground = ImageMath.lambda_eval(
            lambda images: images['convert'](images['max'](images['heights'], 0) * 255 / highest, 'L'), heights=heights)
        reach = max(1, round(5 / self.dot))
        rise = ImageChops.subtract(widen(ground, ImageFilter.MaxFilter, reach),
                                   widen(ground, ImageFilter.MinFilter, reach))
        counts = rise.histogram(inside)
        usual = next(value for value in range(256) if sum(counts[:value + 1]) > 0.7 * sum(counts))
        return widen(rise.point(lambda value: 255 * (value > share * usual)), ImageFilter.MinFilter, reach // 2)


def widen(image, kind, dots):
    while dots > 0:
        image = image.filter(kind(2 * min(dots, 4) + 1))
        dots -= 4
    return image


def old_outline(atlas, sort, name):
    needed = (RANGES.get(name, Range()).outline if sort == 'MOUNTAINS'
              else DESERTS.get(name, Desert(reach=0)).reach is not None)
    return [ring for ring in atlas.lines(sort, name) if area(ring) > 0] if needed else []


class Areas:
    def __init__(self, atlas, borders, codes):
        self.atlas, self.borders, self.codes = atlas, borders, codes
        self.land = [ring for rings in borders.values() for ring in rings]
        self.regions = read_regions({name for desert in DESERTS.values() for name in desert.regions})

    def draw(self, sort, name, countries):
        chain, desert = RANGES.get(name, Range()), DESERTS.get(name, Desert(reach=0))
        old = old_outline(self.atlas, sort, name)
        if sort == 'MOUNTAINS':
            grid, image = self.mountains(chain, name)
        elif name in DESERTS:
            grid, image = self.desert(desert, old)
        else:
            grid = Grid(bounds([point for ring in old for point in ring]))
            image = grid.fill(old)
        rivers = [line for river in desert.rivers for line in self.atlas.lines('RIVER', river)]
        return self.trace(grid, image, name, countries, rivers, chain.least)

    def desert(self, desert, old):
        regions = ([ring for name in desert.regions for ring in self.regions[name]]
                   + self.borders.get(desert.country, []))
        spots = [ring for code in desert.spots for ring in read_spot(code) if area(ring) > 0]
        grid = Grid(grow(bounds([point for ring in (regions if desert.reach is None else old) + spots
                                 for point in ring]), desert.reach or 0))
        image = grid.fill(regions)
        if desert.height:
            image = grid.between(-math.inf, desert.height)
        if desert.reach is not None:
            image = ImageChops.darker(image, grid.near(grid.fill(old), desert.reach))
        image = ImageChops.lighter(image, grid.fill(spots))
        return grid, ImageChops.subtract(
            image, grid.fill([ring for code in desert.without for ring in self.borders[code]]))

    def rough(self, name):
        corners = RANGES.get(name, Range()).corners
        return old_outline(self.atlas, 'MOUNTAINS', name) + [corners] * bool(corners)

    def mountains(self, chain, name):
        rings = self.rough(name)
        west, south, east, north = box = chain.box or bounds([point for ring in rings for point in ring])
        reach = extent(box) * 0.015 if chain.reach is None else chain.reach
        grid = Grid(grow(box, reach))
        inside = ImageChops.darker(grid.fill(rings),
                                   grid.fill([[(west, north), (east, north), (east, south), (west, south)]]))
        image = ImageChops.darker(grid.rugged(inside, chain.steep), grid.near(inside, reach))
        if chain.height:
            image = ImageChops.darker(image, grid.between(chain.height, math.inf))
        return grid, ImageChops.subtract(
            image, grid.fill([ring for each in chain.without for ring in self.rough(each)]))

    def trace(self, grid, image, name, countries, rivers, least):
        def fill(rings):
            return grid.fill([ring for ring in rings if touches(bounds(ring), grid.box)])

        gap = round(grid.longest * 0.013)
        image = widen(widen(image, ImageFilter.MaxFilter, gap), ImageFilter.MinFilter, gap)
        water = ImageChops.subtract(widen(image, ImageFilter.MaxFilter, gap // 2 + 1), fill(self.land))
        image = ImageChops.lighter(image, water)
        for river in rivers:
            ImageDraw.Draw(image).line(grid.place(river), 0, round(grid.longest * 0.016))
        image = image.filter(ImageFilter.GaussianBlur(grid.longest * 0.007)).point(lambda value: 255 * (value > 127))
        image = ImageChops.subtract(
            image, fill([ring for code in self.codes if code not in countries for ring in self.borders[code]]))
        rings = sorted(outlines(image), key=area)
        detail = grid.dot * grid.longest / 500
        lines = [simplify([degrees(x + grid.left, y + grid.top, grid.world) for x, y in ring + ring[:1]], detail)
                 for ring in rings[:1 if rivers else None] if area(ring) < least * area(rings[0])]
        drawn = grid.fill(lines)
        for code in countries:
            if not ImageChops.darker(drawn, fill(self.borders[code])).getbbox():
                raise Unknown(f'{name} does not reach {code}, which is on the list.')
        return lines, detail


def touches(a, b):
    return a[0] < b[2] and a[2] > b[0] and a[1] < b[3] and a[3] > b[1]
