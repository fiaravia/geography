"""Cuts countries into their subdivisions and writes app/assets/subdivisions.bin."""
import math
from collections import defaultdict
from itertools import product
from multiprocessing import Pool

import numpy
from PIL import Image, ImageDraw

from lists import LAND, make
from shapes import EARTH, Map, Part, arcs, encode, number, outlines, owners, simplify
from sources import area, bounds, read_areas, read_layer, unroll

REGIONS = ['AZ', 'BF', 'ES', 'FR', 'GB', 'GN', 'IT', 'LK', 'MK', 'PH', 'SI', 'XK']

NEWER = {'BD': 'BGD', 'CD': 'COD', 'CI': 'CIV', 'CY': 'CYP', 'FI': 'FIN', 'GH': 'GHA', 'HU': 'HUN', 'ID': 'IDN',
         'IE': 'IRL', 'KE': 'KEN', 'KH': 'KHM', 'LV': 'LVA', 'MA': 'MAR', 'NA': 'NAM', 'NP': 'NPL', 'PG': 'PNG',
         'QA': 'QAT', 'SO': 'SOM', 'TD': 'TCD'}

JOINED = {'Vest-Agder': 'Aust-Agder', 'Sogn og Fjordane': 'Hordaland', 'Oppland': 'Hedmark',
          'Sør-Trøndelag': 'Nord-Trøndelag', 'F.A.T.A.': 'K.P.', 'Greater Skopje': 'Skopje'}

OWNERS = {'Crimea': 'UA', 'Sevastopol': 'UA', 'Baikonur': 'KZ'}
LEAST_AREA = 5000
LEAST_LAND = 0.03
FEWEST = 6
LARGEST = 0.5
SIZE = 1000
MARGIN = 8
SMALLEST = 110
OFF = 2


def read_parts():
    parts = defaultdict(lambda: defaultdict(list))
    for fields, rings in read_layer('ne_10m_admin_1_states_provinces'):
        code = OWNERS.get(fields['name'], fields['iso_a2'])
        name = fields['region'] if code in REGIONS else fields['name']
        if name and code not in NEWER:
            parts[code][JOINED.get(name, name)] += [unroll(ring[:-1]) for ring in rings]
    result = {code: list(names.values()) for code, names in parts.items()}
    for code, name in NEWER.items():
        result[code] = list(read_areas(name, 'subdivisions', 'ADM1', 'simplifiedGeometryGeoJSON'))
    return result


def mercator(latitude):
    return math.log(math.tan(math.radians(45 + latitude / 2)))


class Grid:
    def __init__(self, rings):
        west, south, east, north = bounds([point for ring in rings for point in ring])
        width, height = math.radians(east - west), mercator(north) - mercator(south)
        self.scale = SIZE / max(width, height)
        self.size = [math.ceil(length * self.scale) + 2 * MARGIN for length in (width, height)]
        self.left, self.top = math.radians(west) - MARGIN / self.scale, mercator(north) + MARGIN / self.scale

    def draw(self, areas):
        image = Image.new('L', self.size)
        for i, ring in sorted(areas, key=lambda entry: -abs(area(entry[1]))):
            points = [((math.radians(x) - self.left) * self.scale, (self.top - mercator(y)) * self.scale)
                      for x, y in ring]
            ImageDraw.Draw(image).polygon(points, i, i)
        return numpy.array(image)

    def degrees(self, dot):
        return (math.degrees(self.left + dot[0] / self.scale),
                math.degrees(2 * math.atan(math.exp(self.top - dot[1] / self.scale))) - 90)


def spread(labels):
    height, width = labels.shape
    empty = numpy.flatnonzero(labels == 0)
    rows, columns = numpy.divmod(empty, width)
    nearest, distance = numpy.arange(labels.size), numpy.full(len(empty), numpy.inf)
    for step in (1 << i for i in reversed(range(SIZE.bit_length()))):
        for down, right in product((-step, 0, step), repeat=2):
            other = nearest[(rows + down).clip(0, height - 1) * width + (columns + right).clip(0, width - 1)]
            way = numpy.where(labels.ravel()[other], numpy.hypot(rows - other // width, columns - other % width),
                              numpy.inf)
            closer = way < distance
            nearest[empty[closer]], distance[closer] = other[closer], way[closer]
    far = numpy.zeros(labels.size)
    far[empty] = distance
    return labels.ravel()[nearest].reshape(labels.shape), far.reshape(labels.shape)


def shared(labels):
    count = numpy.zeros((256, 256), int)
    for a, b in (labels[1:], labels[:-1]), (labels[:, 1:], labels[:, :-1]):
        numpy.add.at(count, (a[a != b], b[a != b]), 1)
    return (count + count.T)[1:, 1:]


def cut(job):
    code, rings, parts = job
    grid = Grid(rings)
    land = grid.draw((int(area(ring) > 0), ring) for ring in rings) > 0
    labels = grid.draw((i, ring) for i, part in enumerate(parts, 1) for ring in part if area(ring) > 0)
    labels, distance = spread(numpy.where(land, labels, 0))
    while True:
        sizes = numpy.bincount(labels[land], minlength=256)[1:]
        small = min((i for i in range(255) if 0 < sizes[i] < SMALLEST), key=lambda i: sizes[i], default=None)
        if small is None:
            break
        near = shared(numpy.where(land, labels, 0))[small]
        labels[labels == small + 1] = (near if near.any() else shared(labels)[small]).argmax() + 1
    kept = numpy.flatnonzero(sizes)
    if len(kept) < FEWEST or sizes.max() > LARGEST * sizes.sum() or sizes.sum() < LEAST_LAND * SIZE ** 2:
        return code, b''

    areas = {i: outlines(Image.fromarray(numpy.uint8(labels == i + 1) * 255)) for i in kept}
    owner, lines, around = owners(areas), {}, b''
    for rings in areas.values():
        around += number(len(rings))
        for ring in rings:
            pieces = arcs(ring, owner)
            around += number(len(pieces))
            for line, _ in pieces:
                key = min(line, line[::-1])
                around += number(lines.setdefault(key, len(lines)) << 1 | (key != line))
    data = number(len(kept)) + bytes(max(1, round(255 * sizes[i] / sizes.sum())) for i in kept) + number(len(lines))
    for line in lines:
        points = list(map(grid.degrees, line))
        off = [max(OFF, distance[min(y, distance.shape[0] - 1), min(x, distance.shape[1] - 1)] / 2) for x, y in line]
        off = [dots / grid.scale * math.cos(math.radians(latitude)) * EARTH for dots, (_, latitude) in zip(off, points)]
        data += encode(simplify(points, off), 0, min(off))
    return code, data + around


def main():
    world, parts = Map(), read_parts()
    large = [code for code in world.codes
             if sum(Part(ring, world.main[code][0][0]).area for ring in world.borders[code]) >= LEAST_AREA]
    with Pool() as pool:
        cuts = dict(pool.imap_unordered(cut, [(code, world.main[code], parts[code]) for code in large]))
    data = b''.join(number(world.codes.index(code)) + number(len(cuts[code])) + cuts[code]
                    for code in large if cuts[code])
    return [data]


if __name__ == '__main__':
    make(main, ['subdivisions.bin'], LAND)
