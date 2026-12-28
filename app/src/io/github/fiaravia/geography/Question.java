package io.github.fiaravia.geography;

import io.github.fiaravia.geography.World.Country;
import io.github.fiaravia.geography.World.Initial;
import io.github.fiaravia.geography.World.Item;
import io.github.fiaravia.geography.World.Name;
import io.github.fiaravia.geography.World.Place;
import io.github.fiaravia.geography.World.Subdivision;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class Question {

    enum Subject {
        NAME(R.string.name, R.string.names, R.string.linguist),
        CAPITAL(R.string.capital, R.string.capitals, R.string.diplomat),
        FLAG(R.string.flag, R.string.flags, R.string.flag_bearer),
        SHAPE(R.string.shape, R.string.shapes, R.string.mapmaker),
        NEIGHBORS(R.string.neighbors, R.string.neighbors, R.string.good_neighbor),
        CITY(R.string.city, R.string.cities, R.string.city_guide),
        ISLAND(R.string.island, R.string.islands, R.string.islander),
        RIVER(R.string.river, R.string.rivers, R.string.river_pilot),
        LAKE(R.string.lake, R.string.lakes, R.string.angler),
        SEA(R.string.sea, R.string.seas, R.string.captain),
        MOUNTAINS(R.string.mountains, R.string.mountains, R.string.mountaineer),
        DESERT(R.string.desert, R.string.deserts, R.string.nomad);

        final int title;
        final int plural;
        final int badge;

        Subject(int title, int plural, int badge) {
            this.title = title;
            this.plural = plural;
            this.badge = badge;
        }
    }

    enum Answer {
        COUNTRY(R.string.country),
        CAPITAL(R.string.capital),
        FLAG(R.string.flag),
        SHAPE(R.string.shape),
        MAP(R.string.map),

        NAME(R.string.name);

        final int title;

        Answer(int title) {
            this.title = title;
        }
    }

    enum Clue {
        NAME, LOCAL_NAME, OLD_NAME, LETTER, CAPITAL, FACT, FLAG, PIECES, SHAPE, COAST, SUBDIVISIONS, GROUP, SIZE,
        NEIGHBORS, SHORE, WATER, PLACE, PLACE_NAME
    }

    enum Kind {
        NAME_TO_CAPITAL(Subject.NAME, Clue.NAME, Answer.CAPITAL, R.string.name_to_capital),
        NAME_TO_FLAG(Subject.NAME, Clue.NAME, Answer.FLAG, R.string.name_to_flag),
        NAME_TO_SHAPE(Subject.NAME, Clue.NAME, Answer.SHAPE, R.string.name_to_shape),
        NAME_TO_MAP(Subject.NAME, Clue.NAME, Answer.MAP, R.string.name_to_map),
        LOCAL_NAME_TO_COUNTRY(Subject.NAME, Clue.LOCAL_NAME, Answer.COUNTRY, R.string.local_name_to_country),
        OLD_NAME_TO_COUNTRY(Subject.NAME, Clue.OLD_NAME, Answer.COUNTRY, R.string.old_name_to_country),
        LETTER_TO_COUNTRIES(Subject.NAME, Clue.LETTER, Answer.COUNTRY, R.string.letter_to_countries),
        CAPITAL_TO_COUNTRY(Subject.CAPITAL, Clue.CAPITAL, Answer.COUNTRY, R.string.capital_to_country),
        CAPITAL_TO_FLAG(Subject.CAPITAL, Clue.CAPITAL, Answer.FLAG, R.string.capital_to_flag),
        CAPITAL_TO_SHAPE(Subject.CAPITAL, Clue.CAPITAL, Answer.SHAPE, R.string.capital_to_shape),
        CAPITAL_TO_MAP(Subject.CAPITAL, Clue.CAPITAL, Answer.MAP, R.string.capital_to_map),
        CAPITAL_TO_SPOT(Subject.CAPITAL, Clue.PLACE_NAME, Answer.MAP, R.string.capital_to_spot),
        FACT_TO_COUNTRY(Subject.CAPITAL, Clue.FACT, Answer.COUNTRY, R.string.fact_to_country),
        FACT_TO_CAPITAL(Subject.CAPITAL, Clue.FACT, Answer.CAPITAL, R.string.fact_to_capital),
        FACT_TO_MAP(Subject.CAPITAL, Clue.FACT, Answer.MAP, R.string.fact_to_map),
        FLAG_TO_COUNTRY(Subject.FLAG, Clue.FLAG, Answer.COUNTRY, R.string.flag_to_country),
        FLAG_TO_CAPITAL(Subject.FLAG, Clue.FLAG, Answer.CAPITAL, R.string.flag_to_capital),
        FLAG_TO_SHAPE(Subject.FLAG, Clue.FLAG, Answer.SHAPE, R.string.flag_to_shape),
        FLAG_TO_MAP(Subject.FLAG, Clue.FLAG, Answer.MAP, R.string.flag_to_map),
        PIECES_TO_COUNTRY(Subject.FLAG, Clue.PIECES, Answer.COUNTRY, R.string.pieces_to_country),
        SHAPE_TO_COUNTRY(Subject.SHAPE, Clue.SHAPE, Answer.COUNTRY, R.string.shape_to_country),
        SHAPE_TO_CAPITAL(Subject.SHAPE, Clue.SHAPE, Answer.CAPITAL, R.string.shape_to_capital),
        SHAPE_TO_FLAG(Subject.SHAPE, Clue.SHAPE, Answer.FLAG, R.string.shape_to_flag),
        SHAPE_TO_MAP(Subject.SHAPE, Clue.SHAPE, Answer.MAP, R.string.shape_to_map),
        COAST_TO_COUNTRY(Subject.SHAPE, Clue.COAST, Answer.COUNTRY, R.string.coast_to_country),
        SUBDIVISIONS_TO_COUNTRY(Subject.SHAPE, Clue.SUBDIVISIONS, Answer.COUNTRY, R.string.subdivisions_to_country),
        GROUP_TO_COUNTRIES(Subject.SHAPE, Clue.GROUP, Answer.COUNTRY, R.string.group_to_countries),
        SIZE_TO_COUNTRY(Subject.SHAPE, Clue.SIZE, Answer.COUNTRY, R.string.size_to_country),
        NEIGHBORS_TO_COUNTRY(Subject.NEIGHBORS, Clue.NEIGHBORS, Answer.COUNTRY, R.string.neighbors_to_country),
        SHORE_TO_COUNTRY(Subject.NEIGHBORS, Clue.SHORE, Answer.COUNTRY, R.string.shore_to_country),
        WATER_TO_COUNTRY(Subject.RIVER, Clue.WATER, Answer.COUNTRY, R.string.water_to_country),
        CITY_TO_NAME(Subject.CITY, Clue.PLACE, Answer.NAME, R.string.city_to_name),
        CITY_TO_COUNTRY(Subject.CITY, Clue.PLACE_NAME, Answer.COUNTRY, R.string.city_to_country),
        CITY_TO_MAP(Subject.CITY, Clue.PLACE_NAME, Answer.MAP, R.string.city_to_map),
        ISLAND_TO_NAME(Subject.ISLAND, Clue.PLACE, Answer.NAME, R.string.island_to_name),
        ISLAND_TO_COUNTRY(Subject.ISLAND, Clue.PLACE_NAME, Answer.COUNTRY, R.string.island_to_country),
        ISLAND_TO_MAP(Subject.ISLAND, Clue.PLACE_NAME, Answer.MAP, R.string.island_to_map),
        RIVER_TO_NAME(Subject.RIVER, Clue.PLACE, Answer.NAME, R.string.river_to_name),
        RIVER_TO_COUNTRY(Subject.RIVER, Clue.PLACE_NAME, Answer.COUNTRY, R.string.river_to_country),
        RIVER_TO_MAP(Subject.RIVER, Clue.PLACE_NAME, Answer.MAP, R.string.river_to_map),
        LAKE_TO_NAME(Subject.LAKE, Clue.PLACE, Answer.NAME, R.string.lake_to_name),
        LAKE_TO_COUNTRY(Subject.LAKE, Clue.PLACE_NAME, Answer.COUNTRY, R.string.lake_to_country),
        LAKE_TO_MAP(Subject.LAKE, Clue.PLACE_NAME, Answer.MAP, R.string.lake_to_map),
        SEA_TO_NAME(Subject.SEA, Clue.PLACE, Answer.NAME, R.string.sea_to_name),
        SEA_TO_COUNTRY(Subject.SEA, Clue.PLACE_NAME, Answer.COUNTRY, R.string.sea_to_country),
        SEA_TO_MAP(Subject.SEA, Clue.PLACE_NAME, Answer.MAP, R.string.sea_to_map),
        MOUNTAINS_TO_NAME(Subject.MOUNTAINS, Clue.PLACE, Answer.NAME, R.string.mountains_to_name),
        MOUNTAINS_TO_COUNTRY(Subject.MOUNTAINS, Clue.PLACE_NAME, Answer.COUNTRY, R.string.mountains_to_country),
        MOUNTAINS_TO_MAP(Subject.MOUNTAINS, Clue.PLACE_NAME, Answer.MAP, R.string.mountains_to_map),
        DESERT_TO_NAME(Subject.DESERT, Clue.PLACE, Answer.NAME, R.string.desert_to_name),
        DESERT_TO_COUNTRY(Subject.DESERT, Clue.PLACE_NAME, Answer.COUNTRY, R.string.desert_to_country),
        DESERT_TO_MAP(Subject.DESERT, Clue.PLACE_NAME, Answer.MAP, R.string.desert_to_map);

        final Subject subject;
        final Clue clue;
        final Answer answer;
        final int text;

        Kind(Subject subject, Clue clue, Answer answer, int text) {
            this.subject = subject;
            this.clue = clue;
            this.answer = answer;
            this.text = text;
        }

        boolean isAboutPlace() {
            return subject.compareTo(Subject.CITY) >= 0 && clue != Clue.WATER;
        }

        boolean colorsMap() {
            return answer == Answer.SHAPE || clue == Clue.PLACE_NAME
                    || subject.compareTo(Subject.SHAPE) >= 0 && answer != Answer.MAP;
        }

        Set<Subject> subjects() {
            return switch (answer) {
                case CAPITAL -> EnumSet.of(subject, Subject.CAPITAL);
                case FLAG -> EnumSet.of(subject, Subject.FLAG);
                case SHAPE -> EnumSet.of(subject, Subject.SHAPE);
                default -> EnumSet.of(subject);
            };
        }

        static List<Kind> of(Subject subject, Answer answer) {
            return Stream.of(values())
                    .filter(kind -> subject == null || kind.subject == subject)
                    .filter(kind -> answer == null || kind.answer == answer)
                    .collect(Collectors.toList());
        }
    }

    enum Grade {
        WRONG("⬛"),
        CLOSE("🟨"),
        RIGHT("🟩");

        final String square;

        Grade(String square) {
            this.square = square;
        }
    }

    static final int DAILY = 5;
    static final int OPTIONS = 6;
    static final int PIECES = 6;
    static final int MISTAKES = 1;
    private static final int SMALLEST_GROUP = 2;
    private static final int LARGEST_GROUP = 5;
    private static final int LEAST_AREA = 5000;
    private static final double LEAST_SHARE = 1 / 4.0;
    private static final double LEAST_SHOWN = 1 / 2.0;
    private static final double MOST_SHOWN = 2 / 3.0;
    private static final int TRIES = 10;
    private static final int CLOSE_DISTANCE = 1000;
    private static final int NEAREST = 3;
    private static final int RIGHT_SPOT = 150;
    private static final int CLOSE_SPOT = 500;
    private static final int RIVER_REACH = 2;
    private static final int SMALLEST_TURN = 45;
    private static final double LARGER = 1.25;
    private static final double TOO_LARGE = 4;
    private static final long SPREAD = 0x9E3779B97F4A7C15L;

    private static final List<String> SAME_FLAG = List.of("TD", "RO", "ID", "MC");

    final Kind kind;
    final Country country;
    final List<Country> wanted;
    final Initial initial;
    final Place place;
    final Country other;

    final List<Country> options;
    final List<Integer> pieces;
    final boolean rotated;
    final boolean mirrored;
    final float degrees;
    final boolean west;

    private final World world;

    private Question(World world, Kind kind, Item item, Random random) {
        this.world = world;
        this.kind = kind;
        Country first = main(item);
        initial = item instanceof Initial letter ? letter : null;
        place = kind.isAboutPlace() ? (Place) item : kind == Kind.CAPITAL_TO_SPOT ? first.seat : null;
        west = first.east == null || first.west != null && random.nextBoolean();
        switch (kind.clue) {
            case SIZE -> {
                List<Country> partners = partners(world, first);
                Country partner = partners.get(random.nextInt(partners.size()));
                country = first.area > partner.area ? first : partner;
                other = country == first ? partner : first;
            }
            case SHORE -> {
                country = (west ? first.west : first.east).country();
                other = first;
            }
            default -> {
                country = first;
                other = null;
            }
        }
        wanted = initial != null ? initial.countries
                : kind.clue == Clue.GROUP ? grow(country, random) : List.of(country);
        options = switch (kind.answer) {
            case FLAG -> pickOptions(country.similarFlags, random);
            case SHAPE -> pickOptions(country.similarShapes, random);
            default -> kind.clue != Clue.SIZE ? List.of()
                    : random.nextBoolean() ? List.of(country, other) : List.of(other, country);
        };
        pieces = kind.clue == Clue.SUBDIVISIONS ? pickSubdivisions(country.subdivisions(), random)
                : shuffled(PIECES, random);
        int change = random.nextInt(3);
        rotated = change != 1;
        mirrored = change != 0;
        degrees = rotated ? SMALLEST_TURN + random.nextInt(360 - 2 * SMALLEST_TURN) : 180 * random.nextInt(2);
    }

    private static List<Integer> shuffled(int count, Random random) {
        List<Integer> numbers = IntStream.range(0, count).boxed().collect(Collectors.toList());
        Collections.shuffle(numbers, random);
        return numbers;
    }

    private static List<Integer> pickSubdivisions(List<Subdivision> all, Random random) {
        double total = all.stream().mapToInt(Subdivision::size).sum();
        int count = (int) Math.ceil(all.size() * (LEAST_SHOWN + random.nextDouble() * (MOST_SHOWN - LEAST_SHOWN)));
        List<Integer> best = List.of();
        double least = Double.MAX_VALUE;
        for (int i = 0; i < TRIES && least > 0; i++) {
            List<Integer> shown = shuffled(all.size(), random).subList(0, count);
            double land = shown.stream().mapToInt(number -> all.get(number).size()).sum() / total;
            double off = Math.max(0, Math.max(LEAST_SHOWN - land, land - MOST_SHOWN));
            if (off < least) {
                least = off;
                best = shown;
            }
        }
        return best;
    }

    private static List<Country> grow(Country first, Random random) {
        List<Country> group = new ArrayList<>(List.of(first));
        int size = SMALLEST_GROUP + random.nextInt(LARGEST_GROUP - SMALLEST_GROUP + 1);
        List<Country> next = additions(group);
        while (group.size() < size && !next.isEmpty()) {
            group.add(next.get(random.nextInt(next.size())));
            next = additions(group);
        }
        return group;
    }

    private static List<Country> additions(List<Country> group) {
        return group.stream().flatMap(country -> country.neighbors.stream()).distinct().filter(neighbor -> {
            List<Country> larger = new ArrayList<>(group);
            larger.add(neighbor);
            double least = larger.stream().mapToDouble(country -> country.area).sum() / larger.size() * LEAST_SHARE;
            return !group.contains(neighbor)
                    && larger.stream()
                            .allMatch(country -> country.clearShape && country.area >= Math.max(LEAST_AREA, least));
        }).collect(Collectors.toList());
    }

    private static Country main(Item item) {
        return item instanceof Place place ? place.countries.get(0)
                : item instanceof Initial initial ? initial.countries.get(0) : (Country) item;
    }

    private static List<Country> partners(World world, Country country) {
        return world.countries.stream().filter(partner -> {
            double ratio = (double) Math.max(country.area, partner.area) / Math.min(country.area, partner.area);
            return partner.clearShape && ratio >= LARGER && ratio <= TOO_LARGE;
        }).collect(Collectors.toList());
    }

    private List<Country> pickOptions(List<Country> similar, Random random) {
        List<Country> result = new ArrayList<>(similar);
        Collections.shuffle(result, random);
        result.subList(OPTIONS - 1, result.size()).clear();
        result.add(random.nextInt(OPTIONS), country);
        return result;
    }

    static List<Question> daily(World world, long day) {
        List<Question> result = new ArrayList<>();
        List<Subject> subjects = Arrays.asList(Subject.values());
        int count = subjects.size();
        Collections.shuffle(subjects, new Random(day / count * SPREAD));
        for (long number = day * DAILY; number < (day + 1) * DAILY; number++) {
            result.add(daily(world, subjects.get((int) (number % count)), number / count, result));
        }
        return result;
    }

    private static Question daily(World world, Subject subject, long turn, List<Question> before) {
        Random random = new Random((turn * Subject.values().length + subject.ordinal()) * SPREAD);
        List<Kind> kinds = Kind.of(subject, null);
        Collections.shuffle(kinds, random);
        kinds.sort(Comparator.comparingLong(kind ->
                before.stream().filter(question -> question.kind.answer == kind.answer).count()));
        Kind kind = kinds.get(0);
        List<Item> items = items(world, world.shared, item -> suits(world, kind, item));
        order(items, turn, kind.ordinal());
        return items.stream()
                .filter(item -> !world.unfair.contains(kind + " " + item.key))
                .map(item -> new Question(world, kind, item, random))
                .filter(question -> before.stream()
                        .allMatch(other -> Collections.disjoint(other.wanted, question.wanted)))
                .findFirst().get();
    }

    private static <T> void order(List<T> all, long turn, int number) {
        int size = all.size();
        Collections.shuffle(all, new Random((turn / size * Kind.values().length + number) * SPREAD));
        Collections.rotate(all, (int) -(turn % size));
        Collections.rotate(all.subList(1, size), size / 2);
    }

    static Country countryOfTheDay(World world, long day) {
        List<Question> questions = daily(world, day);
        List<Country> countries = new ArrayList<>(world.countries);
        order(countries, day % countries.size(), -1);
        return countries.stream()
                .filter(country -> questions.stream().noneMatch(question -> question.wanted.contains(country)))
                .findFirst().get();
    }

    private static List<Item> items(World world, List<Initial> initials, Predicate<Item> wanted) {
        return Stream.of(world.countries, world.places, initials).flatMap(List::stream).filter(wanted)
                .collect(Collectors.toList());
    }

    static boolean suits(World world, Kind kind, Item item) {
        if (item instanceof Place place) {
            return place.subject == kind.subject && kind.isAboutPlace() && (kind.answer != Answer.NAME
                    || place.subject != Subject.CITY || main(place).clearShape);
        }
        if (item instanceof Initial || kind.clue == Clue.LETTER) {
            return item instanceof Initial && kind.clue == Clue.LETTER;
        }
        Country country = (Country) item;
        if (kind.isAboutPlace() || kind.answer == Answer.SHAPE && !country.clearShape) {
            return false;
        }
        return switch (kind.clue) {
            case LOCAL_NAME -> !country.localName.isEmpty();
            case OLD_NAME -> !country.oldName.isEmpty();
            case PLACE_NAME -> country.seat != null;
            case FLAG -> kind.answer == Answer.SHAPE || !SAME_FLAG.contains(country.code);
            case PIECES -> !SAME_FLAG.contains(country.code);
            case SHAPE -> country.clearShape;
            case SIZE -> country.clearShape && !partners(world, country).isEmpty();
            case COAST -> country.clearCoast;
            case SUBDIVISIONS -> country.subdivisions != null;
            case GROUP -> !additions(List.of(country)).isEmpty();
            case WATER -> country.waters != null;
            case SHORE -> country.west != null || country.east != null;
            case NEIGHBORS -> world.countries.stream().noneMatch(other ->
                    other != country && other.neighbors.containsAll(country.neighbors));
            default -> true;
        };
    }

    static boolean isFair(World world, Kind kind, Item item) {
        if (item instanceof Place place) {
            return kind.answer == Answer.NAME || isUnique(world, place) && (kind.answer != Answer.COUNTRY
                    || place.countries.stream().noneMatch(country -> shareName(country.names, place.names)));
        }
        if (!(item instanceof Country country)) {
            return true;
        }
        return switch (kind) {
            case NAME_TO_CAPITAL, CAPITAL_TO_COUNTRY -> !shareName(country.names, country.capitals);
            case LOCAL_NAME_TO_COUNTRY -> !tellsName(world, country, country.localName);
            case OLD_NAME_TO_COUNTRY -> !tellsName(world, country, country.oldName);
            case CAPITAL_TO_SPOT -> country.seat.name().equals(country.capital());
            default -> true;
        };
    }

    private static boolean isUnique(World world, Place place) {
        String name = place.names.get(0).plain();
        return world.places.stream().noneMatch(other ->
                other != place && other.subject == place.subject && other.names.get(0).plain().equals(name));
    }

    private static boolean shareName(List<Name> a, List<Name> b) {
        String first = a.get(0).plain();
        String second = b.get(0).plain();
        return first.contains(second) || second.contains(first);
    }

    private static boolean tellsName(World world, Country country, String other) {
        String shown = world.language.simplify(other);
        String name = country.names.get(0).plain();
        return shown.contains(name) || name.contains(shown) || editDistance(shown, name) <= typos(shown);
    }

    boolean isTyped() {
        return options.isEmpty() && kind.answer != Answer.MAP;
    }

    boolean asksForSpot() {
        return kind.clue == Clue.PLACE_NAME && kind.answer == Answer.MAP;
    }

    Item find(String typed, List<Country> found) {
        String text = world.language.simplify(typed);
        List<Item> all = new ArrayList<>(kind.answer == Answer.NAME ? List.of(place) : wanted);
        all.removeAll(found);
        all.addAll(candidates());
        Item nearest = Collections.min(all, Comparator.comparingInt(item -> distance(text, item)));
        return distance(text, nearest) <= typos(text) ? nearest : null;
    }

    private static int typos(String text) {
        return (text.length() + 1) / 4;
    }

    boolean isMistake(String typed, Country chosen) {
        return initial == null || !Language.initial(typed).equals(initial.name())
                || initial.continent != null && !chosen.continents.contains(initial.continent);
    }

    Grade grade(int found) {
        return found == wanted.size() ? Grade.RIGHT : 2 * found >= wanted.size() ? Grade.CLOSE : Grade.WRONG;
    }

    Grade grade(Item chosen) {
        if (chosen == null) {
            return Grade.WRONG;
        }
        if (chosen instanceof Place other) {
            return other == place ? Grade.RIGHT
                    : Collections.disjoint(other.countries, place.countries) ? Grade.WRONG : Grade.CLOSE;
        }
        Country answer = (Country) chosen;
        List<Country> right = kind.isAboutPlace() ? place.countries : List.of(country);
        if (right.contains(answer)) {
            return Grade.RIGHT;
        }
        return kind.clue != Clue.SIZE && right.stream().anyMatch(each -> areNear(each, answer))
                ? Grade.CLOSE : Grade.WRONG;
    }

    Grade grade(float longitude, float latitude) {
        boolean along = kind.subject == Subject.RIVER
                && place.countries.stream().anyMatch(each -> each.contains(longitude, latitude));
        return along || isNear(longitude, latitude) ? Grade.RIGHT
                : isWithin(CLOSE_SPOT, longitude, latitude) ? Grade.CLOSE : Grade.WRONG;
    }

    boolean isNear(float longitude, float latitude) {
        return isWithin(RIGHT_SPOT, longitude, latitude);
    }

    private boolean isWithin(int kilometers, float longitude, float latitude) {
        return place.distance(longitude, latitude) <= kilometers * (kind.subject == Subject.RIVER ? RIVER_REACH : 1);
    }

    private boolean areNear(Country country, Country chosen) {
        return country.neighbors.contains(chosen) || country.distance(chosen) < CLOSE_DISTANCE
                || country.neighbors.isEmpty() && isAmongNearest(country, chosen);
    }

    private boolean isAmongNearest(Country country, Country chosen) {
        double distance = country.distance(chosen);
        long nearer = world.countries.stream()
                .filter(other -> other != country && country.distance(other) < distance)
                .count();
        return nearer < NEAREST;
    }

    List<String> suggestions(String text) {
        String typed = Language.plain(text.strip());
        String simple = world.language.simplify(typed);
        List<Name> starting = new ArrayList<>();
        List<Name> containing = new ArrayList<>();
        for (Item other : candidates()) {
            List<Name> names = answers(other);
            if (names.stream().anyMatch(name -> name.plain().startsWith(simple))) {
                starting.add(names.get(0));
            } else if (names.stream()
                    .anyMatch(name -> name.plain().contains(simple) || Language.plain(name.text()).contains(typed))) {
                containing.add(names.get(0));
            }
        }
        starting.sort(Comparator.comparing(Name::plain));
        containing.sort(Comparator.comparing(Name::plain));
        return Stream.concat(starting.stream(), containing.stream()).map(Name::text).collect(Collectors.toList());
    }

    private List<? extends Item> candidates() {
        return kind.answer != Answer.NAME ? world.countries
                : world.places.stream().filter(other -> other.subject == place.subject).collect(Collectors.toList());
    }

    private List<Name> answers(Item item) {
        return kind.answer == Answer.CAPITAL ? ((Country) item).capitals : item.names;
    }

    private int distance(String text, Item item) {
        int nearest = Integer.MAX_VALUE;
        for (Name name : answers(item)) {
            nearest = Math.min(nearest, editDistance(text, name.plain()));
        }
        return nearest;
    }

    private static int editDistance(String a, String b) {
        int[] row = new int[b.length() + 1];
        Arrays.setAll(row, i -> i);
        for (int i = 1; i <= a.length(); i++) {
            int diagonal = row[0];
            row[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int change = diagonal + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                diagonal = row[j];
                row[j] = Math.min(change, 1 + Math.min(row[j], row[j - 1]));
            }
        }
        return row[b.length()];
    }

    static final class Practice {

        private final List<Deck> decks = new ArrayList<>();
        private int turn;

        Practice(World world, Subject subject, Answer answer) {
            Random random = new Random();
            for (Subject each : Subject.values()) {
                List<Kind> kinds = Kind.of(each, answer);
                if ((subject == null || subject == each) && !kinds.isEmpty()) {
                    decks.add(new Deck(world, kinds, random));
                }
            }
            Collections.shuffle(decks, random);
        }

        Question next() {
            return decks.get(turn++ % decks.size()).next();
        }
    }

    private static final class Deck {

        private final World world;
        private final Random random;
        private final List<Kind> kinds;
        private final List<Item> items;

        Deck(World world, List<Kind> kinds, Random random) {
            this.world = world;
            this.random = random;
            this.kinds = kinds;
            items = items(world, world.initials, item -> kinds.stream().anyMatch(kind -> canAsk(kind, item)));
            Collections.shuffle(kinds, random);
            Collections.shuffle(items, random);
        }

        Question next() {
            Kind kind = kinds.remove(0);
            kinds.add(kind);
            Item item = items.stream().filter(each -> canAsk(kind, each)).findFirst().get();
            items.remove(item);
            items.add(item);
            return new Question(world, kind, item, random);
        }

        private boolean canAsk(Kind kind, Item item) {
            return suits(world, kind, item) && isFair(world, kind, item);
        }
    }
}
