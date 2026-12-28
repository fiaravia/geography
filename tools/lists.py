"""Reads the lists of countries and places, and writes the data files."""
import ast
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / 'app/assets'
MADE = ROOT / 'tools/made.txt'
LAND = 'ISLAND', 'LAKE', 'SEA'
ALL = *LAND, 'RIVER', 'MOUNTAINS', 'DESERT', 'CITY'


class Unknown(Exception):
    pass


def read(name):
    return (ASSETS / name).read_text(encoding='utf-8').splitlines()


def read_codes():
    return [line.split('|')[0] for line in read('countries.txt')]


def read_places():
    for line in read('places.txt'):
        sort, name, countries = line.split('|')
        yield sort, name, countries.split()


def make(work, files, sorts=()):
    lines = read_codes() + [line for line in read('places.txt') if line.split('|')[0] in sorts]
    loaded = {Path(module.__file__).resolve() for module in list(sys.modules.values())
              if getattr(module, '__file__', None)}
    loaded.remove(Path(__file__).resolve())
    code = [ast.dump(ast.parse(path.read_text(encoding='utf-8'))) for path in sorted(loaded)
            if path.parent == MADE.parent]
    sums = [zlib.crc32(''.join(f'{line}\n' for line in part).encode()) for part in (lines, code)]
    origin = f'{",".join(sorts) or "-"} {sums[0]:08x} {sums[1]:08x}'
    made = dict(line.split(' ', 1) for line in MADE.read_text().splitlines()) if MADE.exists() else {}
    if all(made.get(file) == origin for file in files):
        print(*files, 'up to date')
        return
    try:
        results = work()
    except Unknown as problem:
        sys.exit(f'{" and ".join(files)} not made. {problem}')
    for file, data in zip(files, results):
        (ASSETS / file).write_bytes(data)
        made[file] = origin
    MADE.write_text(''.join(f'{file} {made[file]}\n' for file in sorted(made)), newline='\n')
    print(*files, 'made')
