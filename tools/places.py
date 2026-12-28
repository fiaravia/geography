"""Finds the places on the list and writes app/assets/places.bin and heights.bin."""
import math
import struct
from collections import defaultdict

from PIL import Image, ImageChops, ImageDraw, ImageFilter

from areas import Areas, degrees, old_outline, range_layers, spot, touches, world_layers
from lists import ALL, Unknown, make, read_places
from shapes import Map, Part, cut, encode, extent, fills, island_size, number, outlines, simplify
from sources import BERING_STRAIT, NAMES, Atlas, bounds, contains, read_layer, simple, unroll

CITIES = {'Andorra la Vella': (1.522, 42.506), 'Ciudad de la Paz': (10.823, 1.589), 'Ganja': (46.361, 40.683),
          'Ngerulmud': (134.624, 7.501)}

COARSEST = 4
SMALLEST_FOCUS = 3
WIDER, HIGHER = 3.75, 2.5

LIMITS = {'Adriatic Sea': (39.95, 1), 'Río de la Plata': (-34, -1)}


def join(parts):
    lines = []
    for part in parts:
        part = list(part)
        while True:
            other = next((line for line in lines if min(math.dist(a, b) for a in (line[0], line[-1])
                                                        for b in (part[0], part[-1])) < 1e-3), None)
            if other is None:
                break
            lines.remove(other)
            if math.dist(other[0], part[0]) < 1e-3 or math.dist(other[-1], part[-1]) < 1e-3:
                other.reverse()
            part = other + part[1:] if math.dist(other[-1], part[0]) < 1e-3 else part + other[1:]
        lines.append(part)
    return lines


def trim(line, others):
    for _ in range(2):
        start = next((i for i, point in enumerate(line) if not any(contains(ring, point) for ring in others)),
                     len(line))
        line = line[start:][::-1]
    return line


def course(parts, lake, others):
    box = bounds([point for part in parts for point in part])
    others = [ring for ring in others if touches(bounds(ring), box)]
    detail = min(COARSEST, extent(Part([point for part in parts for point in part], parts[0][0]).box) / 250)
    lines = ([part for part in parts if Part(part, part[0]).area > 0] if lake
             else [trim(line, others) for line in join(parts)])
    lines = [simplify(line, detail) for line in lines if line]
    return [line for line in lines if not lake or len(line) > 4], detail


def across(borders, shapes, code, city, step):
    longitude, latitude = city
    gap = 200 / 111 / math.cos(math.radians(latitude))
    ahead = []
    for other, rings in borders.items():
        for ring in rings:
            crossings = sorted((x2 - x1) * (latitude - y1) / (y2 - y1) + x1
                               for (x1, y1), (x2, y2) in zip(ring, ring[1:] + ring[:1])
                               if (y1 > latitude) != (y2 > latitude))
            for west, east in zip(crossings[::2], crossings[1::2]):
                for turn in -360, 0, 360:
                    start, end = sorted((step * (west + turn - longitude), step * (east + turn - longitude)))
                    if end > -0.2 and start < 360:
                        ahead.append((start, end, other, other in shapes and ring in shapes[other]))
    shore, first = 0, None
    for start, end, other, large in sorted(ahead):
        if other == code:
            shore = max(shore, end)
        elif start - shore <= gap or first not in (None, other):
            break
        elif large and end - start > gap / 15:
            return other, start
        else:
            first = other
    return None, 0


def halves(sea):
    edge = BERING_STRAIT + 360
    if bounds([point for ring in sea for point in ring])[2] <= edge:
        return [sea]
    turned = [[(y, x % 360) for x, y in ring] for ring in sea]
    pieces = [[[(x - shift, y) for y, x in cut(ring, edge, side)] for ring in turned]
              for side, shift in ((-1, 0), (1, 360))]
    return [[ring for ring in piece if ring] for piece in pieces]


def cover(sea, land):
    west, south, east, north = bounds([point for ring in sea for point in ring])
    step = max(east - west, north - south) / 200
    size = round((east - west) / step) + 12, round((north - south) / step) + 12

    def fill(rings):
        image = Image.new('L', size)
        for ring in rings:
            ImageDraw.Draw(image).polygon([((x - west) / step + 6, (north - y) / step + 6) for x, y in ring], 255, 255)
        return image
    window = west - 6 * step, south - 6 * step, east + 6 * step, north + 6 * step
    water = fill(sea)
    ground = fill(ring for ring in land if touches(bounds(ring), window) and Part(ring, ring[0]).area > 0)
    grown = ImageChops.lighter(water, ImageChops.darker(water.filter(ImageFilter.MaxFilter(7)), ground))
    result = []
    for ring in outlines(grown):
        points = [(west + (x - 6) * step, north - (y - 6) * step) for x, y in ring]
        box = bounds(points)
        if Part(points, points[0]).area > 0 and max(box[2] - box[0], box[3] - box[1]) > 12 * step:
            result.append(simplify(points + points[:1], step * 111 * 1.3))
    return result, step * 111 * 1.3


def surroundings(island, land):
    west, north, east, south = bounds([spot(point, 360) for ring in island for point in ring])
    x, y, size = (west + east) / 2, (north + south) / 2, max(east - west, south - north)
    focus, farthest = size, min(SMALLEST_FOCUS, 4 * size)

    def corner(side):
        return degrees(x + side * WIDER / 2 * farthest, y - side * HIGHER / 2 * farthest, 360)
    others = [ring for ring in land if touches(bounds(ring), (*corner(-1), *corner(1))) and ring not in island]

    def dots(rings):
        image = Image.new('1', (150, 100))
        for ring in rings:
            points = [(right - x, down - y) for right, down in (spot(point, 360) for point in ring)]
            ImageDraw.Draw(image).polygon([(75 + right / focus * 40, 50 + down / focus * 40)
                                           for right, down in points], 1)
        return image.histogram()[-1]
    while focus < farthest:
        if dots(others) >= dots(island):
            return focus
        focus *= 1.2
    return min(SMALLEST_FOCUS, size)


def find_cities(places):
    towns = defaultdict(list)
    for fields, _ in read_layer('ne_10m_populated_places_simple'):
        towns[fields['iso_a2']].append(fields)
        towns['XK' if fields['adm0_a3'] == 'KOS' else 'SO' if fields['adm0_a3'] == 'SOL' else ''].append(fields)
    for sort, name, countries in places:
        if sort == 'CITY':
            wanted = {simple(each) for each in NAMES.get(name, [name])}
            found = [town for town in towns[countries[0]]
                     if wanted & {simple(town['name']), simple(town['nameascii']), simple(town['namealt'])}]
            if name in CITIES:
                yield name, countries[0], CITIES[name]
            elif found:
                town = max(found, key=lambda fields: float(fields['pop_max']))
                yield name, countries[0], unroll([(float(town['longitude']), float(town['latitude']))])[0]
            else:
                raise Unknown(f'Natural Earth has no CITY {countries[0]} {name}. NAMES in tools/sources.py can tell '
                              'what it is called there, or CITIES in tools/places.py where it lies.')


def look_up(places, atlas):
    for sort, name, _ in places:
        if sort in ('RIVER', 'LAKE', 'SEA'):
            atlas.lines(sort, name)
        elif sort in ('MOUNTAINS', 'DESERT'):
            old_outline(atlas, sort, name)


def main():
    places, atlas = list(read_places()), Atlas()
    cities = {(name, code): point for name, code, point in find_cities(places)}
    look_up(places, atlas)
    world = Map()
    capitals = {}
    for (_, code), point in cities.items():
        capitals.setdefault(code, point)
    land = [ring for rings in world.borders.values() for ring in rings]
    areas = Areas(atlas, world.borders, world.codes)

    records, layers = b'', world_layers()
    for code in world.codes:
        size = sum(Part(ring, world.main[code][0][0]).area for ring in world.borders[code])
        records += struct.pack('>i', round(size))
        for step in -1, 1:
            other, way = (across(world.borders, world.main, code, capitals[code], step) if code in capitals
                          else (None, 0))
            records += struct.pack('>BH', world.codes.index(other) if other else 255, round(way * 100))

    for sort, name, countries in places:
        if sort == 'CITY':
            records += struct.pack('>2h', *(round(value * 100) for value in cities[name, countries[0]]))
        elif sort == 'ISLAND':
            rings = world.islands[name]
            size = island_size([point for ring in rings for point in ring])
            scattered = not fills(sum(Part(ring, rings[0][0]).area for ring in rings), size)
            records += (struct.pack('>?H', scattered, round(surroundings(rings, land) * 10000))
                        + world.refer(countries, rings))
        else:
            if sort in ('RIVER', 'LAKE'):
                others = [ring for code in world.codes if code not in countries for ring in world.borders[code]]
                lines, detail = course([line for line in atlas.lines(sort, name) if len(line) > 1],
                                       sort == 'LAKE', others)
            elif sort == 'SEA':
                sea = [cut(ring, *LIMITS.get(name, (-90, 1))) for ring in atlas.lines(sort, name)
                       if Part(ring, ring[0]).area > 0]
                covers = [cover(half, land) for half in halves(sea)]
                lines, detail = [line for half, _ in covers for line in half], min(detail for _, detail in covers)
            else:
                lines, detail = areas.draw(sort, name, countries)
            if sort == 'MOUNTAINS':
                layers += range_layers(lines)
            records += number(len(lines)) + b''.join(encode(line, 0, detail) for line in lines)
    return records, layers


if __name__ == '__main__':
    make(main, ['places.bin', 'heights.bin'], ALL)
