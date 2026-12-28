package io.github.fiaravia.geography;

import android.content.Context;

import io.github.fiaravia.geography.Question.Subject;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class World {

    record Name(String text, String plain) {
    }

    abstract static class Item {

        final String key;
        final List<Name> names;

        private Item(String key, List<Name> names) {
            this.key = key;
            this.names = names;
        }

        String name() {
            return names.get(0).text();
        }
    }

    enum Continent {
        AFRICA(R.string.africa, -26, -36, 60, 38),
        ASIA(R.string.asia, 26, -11, 146, 56),
        EUROPE(R.string.europe, -25, 34, 50, 71),
        NORTH_AMERICA(R.string.north_america, -168, 7, -52, 60),
        SOUTH_AMERICA(R.string.south_america, -82, -56, -34, 13),
        OCEANIA(R.string.oceania, 112, -47, 191, 20);

        final int title;
        final float west;
        final float south;
        final float east;
        final float north;

        Continent(int title, float west, float south, float east, float north) {
            this.title = title;
            this.west = west;
            this.south = south;
            this.east = east;
            this.north = north;
        }
    }

    static final class Country extends Item {
        final String code;
        List<Name> capitals;
        final String fact;
        final String localName;
        final String oldName;
        final String history;
        final List<Continent> continents;

        final List<Country> neighbors = new ArrayList<>();

        float longitude;
        float latitude;
        float labelLongitude;
        float labelLatitude;

        boolean clearShape;
        boolean clearCoast;
        Line[][] rings;
        Line[][] islands;

        int[] colors;
        int[] shares;
        byte[] flag;
        List<Country> similarFlags;
        List<Country> similarShapes = List.of();
        Place seat;
        int area;
        ByteBuffer waters;
        ByteBuffer subdivisions;
        Shore west;
        Shore east;

        private Country(String[] fields, Language language) {
            super(fields[0], language.names(fields[0] + " names"));
            code = fields[0];
            continents = Stream.of(fields[1].split(";")).map(Continent::valueOf).collect(Collectors.toList());
            localName = fields[2];
            fact = language.text(code + " fact");
            oldName = language.text(code + " old");
            history = language.text(code + " history");
        }

        String capital() {
            return capitals.get(0).text();
        }

        List<Subdivision> subdivisions() {
            ByteBuffer data = subdivisions.duplicate();
            byte[] sizes = new byte[number(data)];
            data.get(sizes);
            Line[] lines = readLines(data);
            List<Subdivision> result = new ArrayList<>();
            for (byte size : sizes) {
                result.add(new Subdivision(size & 0xFF, readRings(data, lines, null, null)));
            }
            return result;
        }

        boolean contains(float longitude, float latitude) {
            boolean inside = false;
            for (Line[] ring : Stream.concat(Stream.of(rings), Stream.of(islands)).collect(Collectors.toList())) {
                float[] points = Line.join(ring);
                for (int i = 0; i < points.length; i += 2) {
                    int j = i > 0 ? i - 2 : points.length - 2;
                    if (points[i + 1] > latitude != points[j + 1] > latitude && longitude < points[i]
                            + (points[j] - points[i]) * (latitude - points[i + 1]) / (points[j + 1] - points[i + 1])) {
                        inside = !inside;
                    }
                }
            }
            return inside;
        }

        double distance(Country other) {
            return kilometers(labelLongitude, labelLatitude, other.labelLongitude, other.labelLatitude);
        }
    }

    static final class Initial extends Item {
        final List<Country> countries;
        final Continent continent;

        private Initial(String letter, List<Country> countries, Continent continent) {
            super(letter + "|" + (continent == null ? "" : continent), List.of(new Name(letter, letter)));
            this.countries = countries;
            this.continent = continent;
        }
    }

    record Subdivision(int size, Line[][] rings) {
    }

    record Shore(Country country, float way) {
    }

    static final class Place extends Item {

        final Subject subject;
        final List<Country> countries = new ArrayList<>();
        private float[][] lines;
        boolean scattered;
        float surroundings;
        float[][][] layers;
        final String about;

        private Place(String[] fields, Language language) {
            super(key(fields), language.names(key(fields) + " names"));
            subject = Subject.valueOf(fields[0]);
            about = language.text(key + " about");
        }

        static String key(String[] fields) {
            return fields[0] + " " + (fields[0].equals("CITY") ? fields[2] + " " : "") + fields[1];
        }

        float[][] lines() {
            return lines;
        }

        double distance(float longitude, float latitude) {
            boolean closed = subject != Subject.CITY && subject != Subject.RIVER;
            boolean inside = false;
            double narrowing = Math.cos(Math.toRadians(latitude));
            double nearest = Double.MAX_VALUE;
            double x = 0;
            double y = 0;
            for (float[] line : lines) {
                for (int i = 0; i < line.length; i += 2) {
                    int j = i > 0 ? i - 2 : closed ? line.length - 2 : 0;
                    double ax = (line[j] - longitude) * narrowing;
                    double ay = line[j + 1] - latitude;
                    double bx = (line[i] - longitude) * narrowing;
                    double by = line[i + 1] - latitude;
                    if (ay > 0 != by > 0 && ax + (bx - ax) * ay / (ay - by) > 0) {
                        inside = !inside;
                    }
                    double length = (bx - ax) * (bx - ax) + (by - ay) * (by - ay);
                    double share = length == 0 ? 0 : -(ax * (bx - ax) + ay * (by - ay)) / length;
                    share = Math.max(0, Math.min(1, share));
                    double distance = Math.hypot(ax + share * (bx - ax), ay + share * (by - ay));
                    if (distance < nearest) {
                        nearest = distance;
                        x = line[j] + share * (line[i] - line[j]);
                        y = line[j + 1] + share * (line[i + 1] - line[j + 1]);
                    }
                }
            }
            return closed && inside ? 0 : kilometers(longitude, latitude, x, y);
        }
    }

    record Line(float[] points, boolean coast, boolean reversed) {

        Line reverse() {
            int last = points.length - 2;
            float[] result = new float[points.length];
            for (int i = 0; i <= last; i += 2) {
                result[last - i] = points[i];
                result[last - i + 1] = points[i + 1];
            }
            return new Line(result, coast, !reversed);
        }

        static float[] join(Line[] ring) {
            float[] result = new float[Stream.of(ring).mapToInt(line -> line.points.length).sum()];
            int position = 0;
            for (Line line : ring) {
                System.arraycopy(line.points, 0, result, position, line.points.length);
                position += line.points.length;
            }
            return result;
        }
    }

    private static final float UNIT = 1e-5f;
    private static final int EARTH_RADIUS = 6371;
    private static final int SIMILAR = 8;
    private static final int LAYERS = 2;

    private static World instance;

    final Language language;
    final List<Country> countries = new ArrayList<>();
    final List<Place> places = new ArrayList<>();
    final List<Initial> initials;
    final List<Initial> shared;
    final Set<String> unfair;
    final float[][][] layers;
    final Line[][] territories;

    private final Map<String, Country> byCode = new HashMap<>();

    World(Function<String, byte[]> files, String code) {
        language = new Language(files, code);
        for (String[] fields : table(files.apply("countries.txt"))) {
            Country country = new Country(fields, language);
            countries.add(country);
            byCode.put(country.code, country);
        }
        initials = initials();
        List<String> letters = lines(files.apply("letters.txt"));
        shared = initials.stream().filter(initial -> letters.contains(initial.key)).collect(Collectors.toList());
        unfair = Set.copyOf(lines(files.apply("unfair.txt")));
        for (String[] fields : table(files.apply("places.txt"))) {
            Place place = new Place(fields, language);
            Stream.of(fields[2].split(" ")).map(byCode::get).forEach(place.countries::add);
            places.add(place);
            Country country = place.countries.get(0);
            if (place.subject == Subject.CITY && country.seat == null) {
                country.seat = place;
            }
        }
        for (Country country : countries) {
            List<Name> capitals = language.names(country.code + " capitals");
            country.capitals = capitals.isEmpty() ? country.seat.names : capitals;
        }
        territories = readShapes(ByteBuffer.wrap(files.apply("shapes.bin")));
        readFlags(ByteBuffer.wrap(files.apply("flags.bin")));
        readPlaces(ByteBuffer.wrap(files.apply("places.bin")));
        layers = readHeights(ByteBuffer.wrap(files.apply("heights.bin")));
        readParts(ByteBuffer.wrap(files.apply("waters.bin")), (index, part) -> countries.get(index).waters = part);
        readParts(ByteBuffer.wrap(files.apply("subdivisions.bin")),
                (index, part) -> countries.get(index).subdivisions = part);
    }

    private List<Initial> initials() {
        List<Initial> initials = new ArrayList<>();
        countries.stream().collect(Collectors.groupingBy(country -> Language.initial(country.name()),
                TreeMap::new, Collectors.toList())).forEach((letter, all) -> {
            initials.add(new Initial(letter, all, null));
            for (Continent continent : Continent.values()) {
                List<Country> some = all.stream().filter(country -> country.continents.get(0) == continent)
                        .collect(Collectors.toList());
                if (some.size() < all.size()) {
                    initials.add(new Initial(letter, some, continent));
                }
            }
        });
        initials.removeIf(initial -> initial.countries.size() < 2);
        return initials;
    }

    private static List<String> lines(byte[] text) {
        return List.of(new String(text, StandardCharsets.UTF_8).split("\n"));
    }

    private static List<String[]> table(byte[] text) {
        return lines(text).stream().map(line -> line.split("\\|", -1)).collect(Collectors.toList());
    }

    static synchronized World get(Context context) {
        String code = Language.of(context).getLanguage();
        if (instance == null || !instance.language.code.equals(code)) {
            instance = new World(name -> read(context, name), code);
        }
        return instance;
    }

    Country country(String code) {
        return byCode.get(code);
    }

    Place place(String key) {
        return places.stream().filter(place -> place.key.equals(key)).findFirst().get();
    }

    static byte[] read(Context context, String name) {
        try (DataInputStream stream = new DataInputStream(context.getAssets().open(name))) {
            byte[] data = new byte[stream.available()];
            stream.readFully(data);
            return data;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Line[][] readShapes(ByteBuffer data) {
        Line[] lines = readLines(data);
        Country[] owners = new Country[lines.length];
        Line[][] others = readRings(data, lines, owners, null);
        while (data.hasRemaining()) {
            Country country = readCountry(data);
            country.longitude = data.getShort() / 100f;
            country.latitude = data.getShort() / 100f;
            country.labelLongitude = data.getShort() / 100f;
            country.labelLatitude = data.getShort() / 100f;
            int flags = data.get();
            country.clearShape = (flags & 1) != 0;
            country.clearCoast = (flags & 2) != 0;
            if (country.clearShape) {
                country.similarShapes = readSimilar(data);
            }
            country.rings = readRings(data, lines, owners, country);
            country.islands = readRings(data, lines, owners, null);
        }
        return others;
    }

    private static Line[][] readRings(ByteBuffer data, Line[] lines, Country[] owners, Country country) {
        Line[][] rings = new Line[number(data)][];
        for (int i = 0; i < rings.length; i++) {
            rings[i] = new Line[number(data)];
            for (int j = 0; j < rings[i].length; j++) {
                int reference = number(data);
                int index = reference >> 1;
                rings[i][j] = (reference & 1) == 0 ? lines[index] : lines[index].reverse();
                if (country != null) {
                    connect(country, owners[index]);
                    owners[index] = country;
                }
            }
        }
        return rings;
    }

    private static void connect(Country country, Country other) {
        if (other != null && other != country && !country.neighbors.contains(other)) {
            country.neighbors.add(other);
            other.neighbors.add(country);
        }
    }

    private static Line[] readLines(ByteBuffer data) {
        Line[] lines = new Line[number(data)];
        Arrays.setAll(lines, i -> readLine(data));
        return lines;
    }

    private static Line readLine(ByteBuffer data) {
        int header = data.get();
        float unit = UNIT * (1 << (header >> 1));
        float[] points = new float[2 * number(data)];
        int x = 0;
        int y = 0;
        for (int i = 0; i < points.length; i += 2) {
            x += signed(data);
            y += signed(data);
            points[i] = x * unit;
            points[i + 1] = y * unit;
        }
        return new Line(points, (header & 1) != 0, false);
    }

    private void readFlags(ByteBuffer data) {
        while (data.hasRemaining()) {
            Country country = readCountry(data);
            int count = data.get();
            country.colors = new int[count];
            country.shares = new int[count];
            for (int i = 0; i < count; i++) {
                int color = data.getInt();
                country.colors[i] = 0xFF000000 | color >>> 8;
                country.shares[i] = color & 0xFF;
            }
            country.similarFlags = readSimilar(data);
            country.flag = new byte[data.getInt()];
            data.get(country.flag);
        }
    }

    private void readPlaces(ByteBuffer data) {
        for (Country country : countries) {
            country.area = data.getInt();
            country.west = readShore(data);
            country.east = readShore(data);
        }
        for (Place place : places) {
            place.lines = switch (place.subject) {
                case CITY -> new float[][]{{data.getShort() / 100f, data.getShort() / 100f}};
                case ISLAND -> {
                    place.scattered = data.get() != 0 || !place.countries.get(0).clearShape;
                    place.surroundings = data.getShort() / 10000f;
                    List<Line[]> rings = rings(place.countries);
                    yield readEach(data, () -> Line.join(rings.get(number(data))));
                }
                default -> readEach(data, () -> readLine(data).points());
            };
        }
    }

    private float[][][] readHeights(ByteBuffer data) {
        float[][][] all = readLayers(data);
        for (Place place : places) {
            if (place.subject == Subject.MOUNTAINS) {
                place.layers = readLayers(data);
            }
        }
        return all;
    }

    private static float[][][] readLayers(ByteBuffer data) {
        float[][][] layers = new float[LAYERS][][];
        Arrays.setAll(layers, i -> readEach(data, () -> readLine(data).points()));
        return layers;
    }

    private static void readParts(ByteBuffer data, BiConsumer<Integer, ByteBuffer> target) {
        while (data.hasRemaining()) {
            int index = number(data);
            int size = number(data);
            target.accept(index, data.slice().limit(size));
            data.position(data.position() + size);
        }
    }

    private Shore readShore(ByteBuffer data) {
        int index = data.get() & 0xFF;
        float way = (data.getShort() & 0xFFFF) / 100f;
        return index < countries.size() ? new Shore(countries.get(index), way) : null;
    }

    private static float[][] readEach(ByteBuffer data, Supplier<float[]> reader) {
        float[][] lines = new float[number(data)][];
        Arrays.setAll(lines, i -> reader.get());
        return lines;
    }

    private List<Line[]> rings(List<Country> countries) {
        List<Line[]> rings = new ArrayList<>();
        for (Country country : countries) {
            rings.addAll(List.of(country.rings));
            rings.addAll(List.of(country.islands));
        }
        rings.addAll(List.of(territories));
        return rings;
    }

    private List<Country> readSimilar(ByteBuffer data) {
        List<Country> similar = new ArrayList<>();
        for (int i = 0; i < SIMILAR; i++) {
            similar.add(countries.get(data.get() & 0xFF));
        }
        return similar;
    }

    private Country readCountry(ByteBuffer data) {
        return byCode.get("" + (char) data.get() + (char) data.get());
    }

    static int number(ByteBuffer data) {
        int result = 0;
        for (int shift = 0; ; shift += 7) {
            byte next = data.get();
            result |= (next & 127) << shift;
            if (next >= 0) {
                return result;
            }
        }
    }

    static int signed(ByteBuffer data) {
        int value = number(data);
        return value >>> 1 ^ -(value & 1);
    }

    static double kilometers(double longitudeA, double latitudeA, double longitudeB, double latitudeB) {
        double a = Math.toRadians(latitudeA);
        double b = Math.toRadians(latitudeB);
        double turn = Math.toRadians(longitudeA - longitudeB);
        double cosine = Math.sin(a) * Math.sin(b) + Math.cos(a) * Math.cos(b) * Math.cos(turn);
        return EARTH_RADIUS * Math.acos(Math.max(-1, Math.min(1, cosine)));
    }
}
