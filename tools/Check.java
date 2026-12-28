package io.github.fiaravia.geography;

import io.github.fiaravia.geography.Question.Practice;
import io.github.fiaravia.geography.Question.Subject;
import io.github.fiaravia.geography.World.Continent;
import io.github.fiaravia.geography.World.Country;
import io.github.fiaravia.geography.World.Name;
import io.github.fiaravia.geography.World.Place;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.CRC32;

import javax.xml.parsers.DocumentBuilderFactory;

final class Check {

    private static final Path ASSETS = Path.of("app/assets");
    private static final Path WORDS = Path.of("app/res");
    private static final List<String> COUNTRY = List.of("names", "capitals", "old", "fact", "history");
    private static final List<String> PLACE = List.of("names", "about");
    private static final Set<String> SOMETIMES = Set.of("capitals", "old");
    private static final Set<String> SENTENCES = Set.of("fact", "history", "about");

    private static final Set<String> problems = new LinkedHashSet<>();

    public static void main(String[] arguments) throws Exception {
        Map<String, List<String>> entries = readLists();
        checkData();
        Map<String, String> english = readTexts("en", entries);
        entries.forEach((key, lines) -> lines.stream()
                .filter(line -> !SOMETIMES.contains(line) && !english.containsKey(key + " " + line))
                .forEach(line -> problems.add("texts/en: " + key + " has no " + line)));
        stopAtProblems();
        Map<String, String> words = readWords(WORDS.resolve("values/strings.xml"));
        Map<String, World> worlds = new HashMap<>();
        for (String code : list(ASSETS.resolve("texts"))) {
            Path file = WORDS.resolve("values-" + code + "/strings.xml");
            Map<String, String> own = code.equals("en") ? words : Files.exists(file) ? readWords(file) : Map.of();
            compareWords(code, words, own);
            Map<String, String> texts = readTexts(code, entries);
            texts.keySet().stream().filter(key -> !english.containsKey(key))
                    .forEach(key -> problems.add("texts/" + code + ": there is no " + key + " in English"));
            worlds.put(code, new World(Check::read, code));
            checkWorld(worlds.get(code));
            tellMissing(code, Stream.concat(
                    words.keySet().stream().filter(key -> !own.containsKey(key)).map(key -> "strings.xml " + key),
                    english.keySet().stream().filter(key -> !texts.containsKey(key))).collect(Collectors.toList()));
        }
        checkDaily(worlds);
        stopAtProblems();
    }

    private static void tellMissing(String code, List<String> missing) throws IOException {
        Path file = Path.of("build/missing-" + code + ".txt");
        Files.deleteIfExists(file);
        if (!missing.isEmpty()) {
            write(file, missing);
        }
        System.out.println(code + ": "
                + (missing.isEmpty() ? "complete" : missing.size() + " texts are missing, listed in " + file));
    }

    private static void write(Path file, Collection<String> lines) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", lines) + "\n");
    }

    private static void stopAtProblems() {
        if (!problems.isEmpty()) {
            problems.forEach(problem -> System.out.println("  " + problem));
            System.exit(1);
        }
    }

    private static byte[] read(String name) {
        try {
            return Files.readAllBytes(ASSETS.resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> list(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).sorted().collect(Collectors.toList());
        }
    }

    private static Map<String, List<String>> readLists() throws IOException {
        Map<String, List<String>> entries = new LinkedHashMap<>();
        Set<String> continents = Stream.of(Continent.values()).map(Enum::name).collect(Collectors.toSet());
        for (String line : Files.readAllLines(ASSETS.resolve("countries.txt"))) {
            String[] fields = line.split("\\|", -1);
            if (fields.length != 3 || !fields[0].matches("[A-Z]{2}")
                    || !continents.containsAll(List.of(fields[1].split(";")))) {
                problems.add("countries.txt: " + line);
            } else if (entries.put(fields[0], COUNTRY) != null) {
                problems.add("countries.txt: " + fields[0] + " is there twice");
            }
        }
        Set<String> codes = Set.copyOf(entries.keySet());
        Set<String> subjects = Stream.of(Subject.values()).filter(subject -> subject.compareTo(Subject.CITY) >= 0)
                .map(Enum::name).collect(Collectors.toSet());
        for (String line : Files.readAllLines(ASSETS.resolve("places.txt"))) {
            String[] fields = line.split("\\|", -1);
            if (fields.length != 3 || !subjects.contains(fields[0]) || fields[1].isBlank()
                    || !codes.containsAll(List.of(fields[2].split(" ")))) {
                problems.add("places.txt: " + line);
            } else if (entries.put(Place.key(fields), PLACE) != null) {
                problems.add("places.txt: " + Place.key(fields) + " is there twice");
            }
        }
        entries.put("WORDS", List.of("ignored"));
        return entries;
    }

    private static void checkData() throws IOException {
        List<String> codes = Files.readAllLines(ASSETS.resolve("countries.txt")).stream()
                .map(line -> line.split("\\|")[0]).collect(Collectors.toList());
        List<String> places = Files.readAllLines(ASSETS.resolve("places.txt"));
        List<String> outdated = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of("tools/made.txt"))) {
            String[] fields = line.split(" ");
            Set<String> subjects = Set.of(fields[1].split(","));
            CRC32 sum = new CRC32();
            Stream.concat(codes.stream(), places.stream().filter(place -> subjects.contains(place.split("\\|")[0])))
                    .forEach(each -> sum.update((each + "\n").getBytes(StandardCharsets.UTF_8)));
            if (!String.format("%08x", sum.getValue()).equals(fields[2])) {
                outdated.add(fields[0]);
            }
        }
        if (!outdated.isEmpty()) {
            problems.add("made from other lists: " + String.join(", ", outdated) + ". Run python tools/update.py");
        }
    }

    private static Map<String, String> readTexts(String code, Map<String, List<String>> entries) throws IOException {
        Map<String, String> texts = new LinkedHashMap<>();
        for (String name : List.of("countries.txt", "places.txt")) {
            String file = "texts/" + code + "/" + name;
            String entry = "";
            Set<String> before = new HashSet<>();
            for (String line : Files.readAllLines(ASSETS.resolve(file))) {
                int colon = line.indexOf(": ");
                if (line.isEmpty() || line.startsWith("#")) {
                    entry = "";
                } else if (entry.isEmpty()) {
                    entry = line;
                    if (!entries.containsKey(entry)) {
                        problems.add(file + ": " + entry + " is not on the list");
                    } else if (!before.add(entry)) {
                        problems.add(file + ": " + entry + " is there twice");
                    }
                } else if (entries.containsKey(entry)) {
                    String field = line.substring(0, Math.max(0, colon));
                    String text = line.substring(colon + 2);
                    if (!entries.get(entry).contains(field)) {
                        problems.add(file + ": " + entry + " has a line that is not known: " + line);
                    } else if (texts.put(entry + " " + field, text) != null) {
                        problems.add(file + ": " + entry + " has two lines with its " + field);
                    } else if (!isWellWritten(text, SENTENCES.contains(field))) {
                        problems.add(file + ": " + entry + " is not written well: " + line);
                    }
                }
            }
        }
        return texts;
    }

    private static boolean isWellWritten(String text, boolean sentence) {
        return !text.isEmpty() && text.equals(text.strip()) && !text.contains("  ")
                && (sentence ? text.matches(".*[.!?]") : !text.matches(".*(;\\S|\\s;|;$).*"));
    }

    private static Map<String, String> readWords(Path file) throws Exception {
        Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file.toFile());
        Map<String, String> words = new LinkedHashMap<>();
        for (String tag : List.of("string", "item")) {
            IntStream.range(0, document.getElementsByTagName(tag).getLength())
                    .mapToObj(document.getElementsByTagName(tag)::item).map(Element.class::cast).forEach(word -> {
                Node parent = word.getParentNode();
                String name = tag.equals("string") ? word.getAttribute("name")
                        : ((Element) parent).getAttribute("name") + " " + word.getAttribute("quantity");
                words.put(name, word.getTextContent());
            });
        }
        return words;
    }

    private static void compareWords(String code, Map<String, String> words, Map<String, String> own) {
        own.forEach((name, text) -> {
            if (!words.containsKey(name)) {
                problems.add("values-" + code + "/strings.xml: " + name + " does not exist in English");
            } else if (!name.endsWith(" one") && !gaps(text).equals(gaps(words.get(name)))) {
                problems.add("values-" + code + "/strings.xml: " + name + " has other gaps than in English: " + text);
            }
        });
    }

    private static List<String> gaps(String text) {
        return Pattern.compile("%(\\d\\$)?[,.\\d]*[a-z]").matcher(text).results().map(MatchResult::group).sorted()
                .collect(Collectors.toList());
    }

    private static void checkWorld(World world) {
        String texts = "texts/" + world.language.code + ": ";
        Map<String, Country> owners = new HashMap<>();
        for (Country country : world.countries) {
            for (Name name : country.names) {
                Country other = owners.putIfAbsent(name.plain(), country);
                if (other != null && other != country) {
                    problems.add(texts + other.code + " and " + country.code + " are both called " + name.text());
                }
            }
            for (String name : List.of(country.name(), country.capital())) {
                if (Pattern.compile("(?U)\\b" + Pattern.quote(name) + "\\b").matcher(country.fact).find()) {
                    problems.add(texts + "the fact of " + country.code + " gives away " + name);
                }
            }
        }
        for (Subject subject : Subject.values()) {
            Practice practice = new Practice(world, subject, null);
            Question.Kind.of(subject, null).forEach(kind -> practice.next());
        }
    }

    private static void checkDaily(Map<String, World> worlds) throws IOException {
        Map<String, List<String>> letters = letters(worlds.get("en"));
        Set<String> unfair = new TreeSet<>();
        for (World world : worlds.values()) {
            letters.entrySet().retainAll(letters(world).entrySet());
            for (Question.Kind kind : Question.Kind.values()) {
                Stream.concat(world.countries.stream(), world.places.stream())
                        .filter(item -> Question.suits(world, kind, item) && !Question.isFair(world, kind, item))
                        .forEach(item -> unfair.add(kind + " " + item.key));
            }
        }
        compare("letters.txt", letters.keySet());
        compare("unfair.txt", unfair);
    }

    private static void compare(String name, Collection<String> lines) throws IOException {
        if (!List.copyOf(lines).equals(Files.readAllLines(ASSETS.resolve(name)))) {
            write(Path.of("build", name), lines);
            problems.add(name + " no longer fits all languages. Replace it with build/" + name);
        }
    }

    private static Map<String, List<String>> letters(World world) {
        Map<String, List<String>> letters = new LinkedHashMap<>();
        world.initials.forEach(initial -> letters.put(initial.key,
                initial.countries.stream().map(country -> country.code).collect(Collectors.toList())));
        return letters;
    }
}
