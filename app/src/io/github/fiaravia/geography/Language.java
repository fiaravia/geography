package io.github.fiaravia.geography;

import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;
import android.text.format.DateFormat;

import io.github.fiaravia.geography.World.Name;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class Language {

    private static final String TEXTS = "texts";
    private static final String ENGLISH = "en";
    private static final String CHOSEN = "language";

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}");
    private static final Pattern SAINT = Pattern.compile("\\b(saint|sankt)\\b");

    final String code;
    private final Map<String, String> texts;
    private final Map<String, String> english;
    private final Pattern ignored;
    private final Pattern ignoredInEnglish;

    Language(Function<String, byte[]> files, String code) {
        this.code = code;
        texts = read(files, code);
        english = code.equals(ENGLISH) ? Map.of() : read(files, ENGLISH);
        ignored = ignored(texts);
        ignoredInEnglish = ignored(english);
    }

    private static Pattern ignored(Map<String, String> texts) {
        return Pattern.compile("\\b("
                + plain(texts.getOrDefault("WORDS ignored", "")).replace(' ', '|') + ")\\b|[^a-z0-9]");
    }

    private static Map<String, String> read(Function<String, byte[]> files, String code) {
        Map<String, String> texts = new HashMap<>();
        for (String file : List.of("countries.txt", "places.txt")) {
            String entry = "";
            for (String line : new String(files.apply(TEXTS + "/" + code + "/" + file), StandardCharsets.UTF_8)
                    .split("\n")) {
                int colon = line.indexOf(": ");
                if (colon < 0) {
                    entry = line;
                } else if (!line.startsWith("#")) {
                    texts.put(entry + " " + line.substring(0, colon), line.substring(colon + 2));
                }
            }
        }
        return texts;
    }

    String text(String key) {
        return texts.getOrDefault(key, english.getOrDefault(key, ""));
    }

    List<Name> names(String key) {
        return Stream.of(names(texts, key, ignored), names(english, key, ignored),
                names(english, key, ignoredInEnglish))
                .flatMap(List::stream).distinct().collect(Collectors.toList());
    }

    private static List<Name> names(Map<String, String> texts, String key, Pattern ignored) {
        return !texts.containsKey(key) ? List.of()
                : Stream.of(texts.get(key).split("; ")).map(name -> new Name(name, simplify(name, ignored)))
                        .collect(Collectors.toList());
    }

    String simplify(String text) {
        return simplify(text, ignored);
    }

    private static String simplify(String text, Pattern ignored) {
        String plain = plain(text);
        String simple = ignored.matcher(plain).replaceAll("");
        return simple.isEmpty() ? plain : simple;
    }

    boolean counts(String word) {
        return !ignored.matcher(plain(word)).matches();
    }

    static String initial(String text) {
        String plain = plain(text);
        return plain.isEmpty() ? "" : plain.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    static String plain(String text) {
        String letters = ACCENTS.matcher(Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD))
                .replaceAll("")
                .replace('ø', 'o').replace('ł', 'l').replace('ı', 'i').replace('ə', 'a').replace("ß", "ss")
                .replace("œ", "oe").replace("æ", "ae");
        return SAINT.matcher(letters).replaceAll("st");
    }

    static List<String> all(Context context) {
        try {
            return List.of(context.getAssets().list(TEXTS));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String chosen(Context context) {
        return QuizActivity.store(context).getString(CHOSEN, "");
    }

    static void choose(Context context, String code) {
        QuizActivity.store(context).edit().putString(CHOSEN, code).apply();
    }

    static Context apply(Context context) {
        List<String> all = all(context);
        LocaleList phone = context.getResources().getConfiguration().getLocales();
        Stream<String> wanted = IntStream.range(0, phone.size()).mapToObj(i -> phone.get(i).getLanguage());
        String code = Stream.concat(Stream.of(chosen(context)), wanted).filter(all::contains).findFirst()
                .orElse(ENGLISH);
        Configuration configuration = new Configuration();
        configuration.setLocale(Locale.forLanguageTag(code));
        return context.createConfigurationContext(configuration);
    }

    static Locale of(Context context) {
        return context.getResources().getConfiguration().getLocales().get(0);
    }

    static String title(String code) {
        Locale locale = Locale.forLanguageTag(code);
        return capitalize(locale.getDisplayLanguage(locale), locale);
    }

    static String date(Context context, LocalDate day, String parts) {
        Locale locale = of(context);
        return capitalize(day.format(DateTimeFormatter.ofPattern(
                DateFormat.getBestDateTimePattern(locale, parts), locale)), locale);
    }

    static String inside(Context context, int word) {
        Locale locale = of(context);
        String text = context.getString(word);
        return locale.getLanguage().equals("de") ? text : text.toLowerCase(locale);
    }

    static String capitalize(String text, Locale locale) {
        return text.substring(0, 1).toUpperCase(locale) + text.substring(1);
    }

    static Collator order(Context context) {
        return Collator.getInstance(of(context));
    }
}
