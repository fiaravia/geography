package io.github.fiaravia.geography;

import android.content.Context;
import android.content.SharedPreferences;

import io.github.fiaravia.geography.Question.Subject;
import io.github.fiaravia.geography.World.Continent;
import io.github.fiaravia.geography.World.Country;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class Badge {

    enum Level {
        NONE(0, 0, 0, 0, 0),
        WOOD(R.string.wood, R.color.wood, 0xFFC39A6B, 0xFF9A6A42, 0xFF63401F),
        BRONZE(R.string.bronze, R.color.bronze, 0xFFC9783A, 0xFFE8AC7A, 0xFF7E4316),
        SILVER(R.string.silver, R.color.silver, 0xFFBDC4CC, 0xFFF1F4F7, 0xFF727B86),
        GOLD(R.string.gold, R.color.gold, 0xFFEBBB3A, 0xFFFFE692, 0xFF97690B);

        final int title;
        final int soft;
        final int face;
        final int line;
        final int dark;

        Level(int title, int soft, int face, int line, int dark) {
            this.title = title;
            this.soft = soft;
            this.face = face;
            this.line = line;
            this.dark = dark;
        }
    }

    private static final int[] FOR_COUNTRY = {1, 5, 10, 20};
    private static final int[] FOR_SUBJECT = {10, 50, 200, 500};
    private static final String RIGHT = "right ";
    private static final String KNOWN = "known countries";
    private static final String NEW = "new badges";
    final Country country;
    final Continent continent;
    final Subject subject;

    private final Context context;
    private final SharedPreferences store;
    private final String key;

    private Badge(Context context, Country country, Continent continent, Subject subject) {
        this.context = context;
        this.country = country;
        this.continent = continent;
        this.subject = subject;
        store = QuizActivity.store(context);
        key = country != null ? country.code : continent != null ? continent.name() : subject.name();
    }

    static Badge of(Context context, Country country) {
        return new Badge(context, country, null, null);
    }

    static List<Badge> continents(Context context) {
        return Stream.of(Continent.values()).map(each -> new Badge(context, null, each, null))
                .collect(Collectors.toList());
    }

    static List<Badge> subjects(Context context) {
        return Stream.of(Subject.values()).map(each -> new Badge(context, null, null, each))
                .collect(Collectors.toList());
    }

    static List<Badge> all(Context context) {
        List<Badge> all = new ArrayList<>(subjects(context));
        all.addAll(continents(context));
        World.get(context).countries.forEach(each -> all.add(of(context, each)));
        return all;
    }

    static void count(Context context, List<Country> countries, Set<Subject> subjects) {
        List<Badge> all = all(context);
        Map<Badge, Level> before = all.stream().collect(Collectors.toMap(each -> each, Badge::level));
        SharedPreferences store = QuizActivity.store(context);
        SharedPreferences.Editor editor = store.edit();
        all.stream().filter(each -> each.country != null && countries.contains(each.country)
                || each.subject != null && subjects.contains(each.subject))
                .forEach(each -> editor.putInt(RIGHT + each.key, each.answers() + 1));
        editor.apply();
        Set<String> earned = new HashSet<>(store.getStringSet(NEW, Set.of()));
        all.stream().filter(each -> each.level() != before.get(each)).forEach(each -> earned.add(each.key));
        store.edit().putStringSet(NEW, earned).apply();
    }

    static boolean hasNew(Context context) {
        return !QuizActivity.store(context).getStringSet(NEW, Set.of()).isEmpty();
    }

    static List<Badge> takeNew(Context context) {
        SharedPreferences store = QuizActivity.store(context);
        Set<String> keys = store.getStringSet(NEW, Set.of());
        store.edit().remove(NEW).apply();
        return all(context).stream().filter(each -> keys.contains(each.key))
                .sorted(Comparator.comparing(Badge::level).reversed()).collect(Collectors.toList());
    }

    static long count(Context context, Level level) {
        return all(context).stream().filter(each -> each.level() == level).count();
    }

    String name() {
        return country != null ? country.name()
                : context.getString(continent != null ? continent.title : subject.badge);
    }

    String title() {
        return subject == null ? context.getString(level().title)
                : context.getString(subject.plural) + ", " + Language.inside(context, level().title);
    }

    String about() {
        String level = level() == Level.NONE ? "" : context.getString(level().title);
        if (continent != null) {
            return (level + "\n" + context.getString(R.string.all_countries, countries().size())).strip();
        }
        String answers = context.getResources().getQuantityString(R.plurals.correct_answers, answers(), answers());
        String line = level.isEmpty() ? answers : level + ", " + answers;
        return country != null ? line : context.getString(subject.plural) + "\n" + line;
    }

    String needs(Level level) {
        if (continent != null) {
            List<Badge> countries = countries();
            return context.getString(R.string.share_of, countries.stream()
                    .filter(each -> each.level().compareTo(level) >= 0).count(), countries.size());
        }
        return context.getString(R.string.number, steps()[level.ordinal() - 1]);
    }

    private int[] steps() {
        return country != null ? FOR_COUNTRY : FOR_SUBJECT;
    }

    int answers() {
        return store.getInt(RIGHT + key, store.getStringSet(KNOWN, Set.of()).contains(key) ? 1 : 0);
    }

    Level level() {
        if (continent != null) {
            return countries().stream().map(Badge::level).min(Comparator.naturalOrder()).get();
        }
        int level = 0;
        while (level < steps().length && answers() >= steps()[level]) {
            level++;
        }
        return Level.values()[level];
    }

    List<Badge> countries() {
        return World.get(context).countries.stream().filter(each -> each.continents.get(0) == continent)
                .map(each -> of(context, each)).collect(Collectors.toList());
    }
}
