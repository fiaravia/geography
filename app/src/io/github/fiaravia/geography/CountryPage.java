package io.github.fiaravia.geography;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import io.github.fiaravia.geography.Question.Subject;
import io.github.fiaravia.geography.World.Country;
import io.github.fiaravia.geography.World.Place;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

final class CountryPage {

    private static final String STUDIED = "studied countries";
    static final int MAP = 200;
    private static final int ROW_WIDTH = 96;
    private static final int ROW_HEIGHT = 64;

    final Country country;
    final View view;
    final ImageView flag;
    final TextView name;

    private final StudyActivity activity;
    private final Pictures pictures;
    private final LinearLayout page;
    private final float density;
    private View enlarged;

    CountryPage(StudyActivity activity, Pictures pictures, Country country) {
        this.activity = activity;
        this.pictures = pictures;
        this.country = country;
        density = activity.getResources().getDisplayMetrics().density;
        view = activity.getLayoutInflater().inflate(R.layout.country, activity.findViewById(R.id.pages), false);
        page = view.findViewById(R.id.page);
        flag = view.findViewById(R.id.flag);
        name = view.findViewById(R.id.name);
        flag.setImageDrawable(pictures.flag(country));
        name.setText(country.name());
        TextView local = view.findViewById(R.id.local);
        local.setText(country.localName);
        local.setVisibility(country.localName.equals(country.name()) || country.localName.isEmpty()
                ? View.GONE : View.VISIBLE);
        Badge badge = Badge.of(activity, country);
        ImageButton coin = view.findViewById(R.id.badge);
        coin.setImageDrawable(pictures.coin(badge));
        coin.setContentDescription(badge.about());
        coin.setOnClickListener(button -> BadgesActivity.show(activity, badge));
        ImageButton check = view.findViewById(R.id.studied);
        showCheck(check);
        check.setOnClickListener(button -> {
            SharedPreferences store = QuizActivity.store(activity);
            Set<String> codes = new HashSet<>(store.getStringSet(STUDIED, Set.of()));
            if (!codes.remove(country.code)) {
                codes.add(country.code);
            }
            store.edit().putStringSet(STUDIED, codes).apply();
            showCheck(check);
            activity.studiedChanged();
        });

        World world = World.get(activity);
        View small = picture(card(null), large(activity, map -> map.show(country)));
        enlarges(small, small, map -> map.show(country));
        if (!country.history.isEmpty()) {
            text(card(activity.getString(R.string.history)), country.history);
        }

        ViewGroup capital = card(activity.getString(R.string.the_capital, country.capital()));
        Place seat = country.seat;
        if (seat != null) {
            View picture = picture(capital, pictures.city(seat, false, 0));
            enlarges(picture, picture, map -> map.visit(seat));
        }
        text(capital, country.fact);
        if (seat != null && !seat.about.isEmpty()) {
            text(capital, seat.about);
        }

        section(world, R.string.major_cities, Set.of(Subject.CITY));
        section(world, R.string.waters, Set.of(Subject.RIVER, Subject.LAKE));
        section(world, R.string.mountains, Set.of(Subject.MOUNTAINS));
        section(world, R.string.deserts, Set.of(Subject.DESERT));
        section(world, R.string.islands_seas, Set.of(Subject.ISLAND, Subject.SEA));

        if (!country.neighbors.isEmpty()) {
            GridLayout grid = new GridLayout(activity);
            grid.setColumnCount(3);
            card(activity.getString(R.string.neighbors)).addView(grid, margins(MATCH_PARENT, WRAP_CONTENT, 12, 4));
            country.neighbors.stream().sorted(Comparator.comparing(Country::name, Language.order(activity)))
                    .forEach(neighbor -> {
                View cell = activity.getLayoutInflater().inflate(R.layout.neighbor, grid, false);
                ImageView image = cell.findViewById(R.id.picture);
                image.setImageDrawable(pictures.flag(neighbor));
                TextView title = cell.findViewById(R.id.title);
                title.setText(neighbor.name());
                cell.setOnClickListener(each -> activity.push(neighbor));
                grid.addView(cell);
            });
        }
    }

    static Set<Country> studied(Context context) {
        Set<String> codes = QuizActivity.store(context).getStringSet(STUDIED, Set.of());
        return World.get(context).countries.stream().filter(each -> codes.contains(each.code))
                .collect(Collectors.toSet());
    }

    static Drawable picture(Context context, Pictures pictures, Place place) {
        if (place.subject == Subject.CITY) {
            return pictures.city(place, true, 0);
        }
        return picture(context, map -> map.visit(place));
    }

    static Drawable picture(Context context, Consumer<MapView> showing) {
        float density = context.getResources().getDisplayMetrics().density;
        return picture(context, showing, Math.round(ROW_WIDTH * density), Math.round(ROW_HEIGHT * density));
    }

    static Drawable large(Context context, Pictures pictures, Place place) {
        if (place.subject == Subject.CITY) {
            return pictures.city(place, false, 0);
        }
        return large(context, map -> map.visit(place));
    }

    static Drawable large(Context context, Consumer<MapView> showing) {
        DisplayMetrics screen = context.getResources().getDisplayMetrics();
        return picture(context, showing, Math.round(screen.widthPixels - 48 * screen.density),
                Math.round(MAP * screen.density));
    }

    private static Drawable picture(Context context, Consumer<MapView> showing, int width, int height) {
        MapView map = new MapView(context, null);
        showing.accept(map);
        return map.picture(width, height);
    }

    static String where(Context context, Place place) {
        Country first = place.countries.get(0);
        return first.seat == place ? context.getString(R.string.capital_of, first.name())
                : list(context, names(context, place.countries));
    }

    static View addRow(Activity activity, ViewGroup card, Drawable picture, String title, String line) {
        View row = activity.getLayoutInflater().inflate(R.layout.row, card, false);
        ImageView image = row.findViewById(R.id.picture);
        float density = activity.getResources().getDisplayMetrics().density;
        image.getLayoutParams().width = Math.round(ROW_WIDTH * density);
        image.getLayoutParams().height = Math.round(ROW_HEIGHT * density);
        StudyActivity.fill(row, picture, title, line, false);
        card.addView(row);
        return row;
    }

    static void onTap(View view, View.OnClickListener action) {
        TypedArray ripple = view.getContext()
                .obtainStyledAttributes(new int[]{android.R.attr.selectableItemBackground});
        view.setForeground(ripple.getDrawable(0));
        ripple.recycle();
        view.setOnClickListener(action);
    }

    static List<String> names(Context context, List<Country> countries) {
        return countries.stream().map(Country::name).sorted(Language.order(context)).collect(Collectors.toList());
    }

    static String list(Context context, List<String> names) {
        int last = names.size() - 1;
        return last == 0 ? names.get(0) : String.join(", ", names.subList(0, last)) + " "
                + and(context, names.get(last)) + " " + names.get(last);
    }

    private static String and(Context context, String next) {
        String and = context.getString(R.string.and);
        return and.equals("e") && Language.initial(next).equals("E") ? "ed" : and;
    }

    boolean shrink() {
        if (enlarged == null) {
            return false;
        }
        grow(enlarged, false);
        enlarged = null;
        return true;
    }

    private void showCheck(ImageButton check) {
        boolean studied = studied(activity).contains(country);
        check.setImageResource(studied ? R.drawable.checked : R.drawable.unchecked);
        check.setContentDescription(activity.getString(studied ? R.string.studied : R.string.not_studied));
    }

    private void section(World world, int title, Set<Subject> subjects) {
        List<Place> places = world.places.stream()
                .filter(place -> subjects.contains(place.subject) && place.countries.contains(country)
                        && place != country.seat)
                .collect(Collectors.toList());
        if (places.isEmpty()) {
            return;
        }
        ViewGroup card = card(activity.getString(title));
        for (Place place : places) {
            List<Country> others = place.countries.stream().filter(each -> each != country)
                    .collect(Collectors.toList());
            String shared = others.isEmpty() ? ""
                    : activity.getString(R.string.shared, list(activity, names(activity, others)));
            View row = addRow(activity, card, picture(activity, pictures, place), place.name(),
                    String.join("\n", place.about, shared).strip());
            enlarges(row, row.findViewById(R.id.picture), map -> map.visit(place));
        }
    }

    private void enlarges(View tapped, View picture, Consumer<MapView> showing) {
        picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        picture.setContentDescription(activity.getString(R.string.enlarge));
        onTap(tapped, view -> {
            ViewGroup large = activity.findViewById(R.id.large);
            MapView map = new MapView(activity, null);
            map.setContentDescription(activity.getString(R.string.map));
            showing.accept(map);
            large.removeViews(1, large.getChildCount() - 1);
            large.addView(map, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
            StudyActivity.pullDown(large.findViewById(R.id.handle), large, this::letGo);
            enlarged = picture;
            grow(picture, true);
        });
    }

    private void letGo(boolean away) {
        View large = activity.findViewById(R.id.large);
        if (away) {
            enlarged = null;
        }
        large.animate()
                .translationY(away ? large.getHeight() : 0)
                .setDuration(Effects.SLIDE)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    if (away) {
                        hide();
                    }
                });
    }

    private void hide() {
        ViewGroup large = activity.findViewById(R.id.large);
        large.setVisibility(View.INVISIBLE);
        large.setTranslationY(0);
        large.removeViews(1, large.getChildCount() - 1);
    }

    private void grow(View picture, boolean out) {
        ViewGroup large = activity.findViewById(R.id.large);
        int[] from = new int[2];
        int[] to = new int[2];
        picture.getLocationInWindow(from);
        ((View) large.getParent()).getLocationInWindow(to);
        float small = (float) picture.getWidth() / large.getWidth();
        large.setPivotX(from[0] - to[0] - large.getLeft() + picture.getWidth() / 2f);
        large.setPivotY(from[1] - to[1] - large.getTop() + picture.getHeight() / 2f);
        if (out) {
            large.setScaleX(small);
            large.setScaleY(small);
            large.setAlpha(0);
            large.setVisibility(View.VISIBLE);
        }
        large.animate()
                .scaleX(out ? 1 : small)
                .scaleY(out ? 1 : small)
                .alpha(out ? 1 : 0)
                .setDuration(Effects.SLIDE)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    if (!out) {
                        hide();
                    }
                });
    }

    private ViewGroup card(String title) {
        ViewGroup card = (ViewGroup) activity.getLayoutInflater().inflate(R.layout.card, page, false);
        TextView heading = card.findViewById(R.id.heading);
        heading.setText(title);
        if (title == null) {
            heading.setVisibility(View.GONE);
            card.setPadding(0, dp(8), 0, dp(8));
        }
        page.addView(card);
        return card;
    }

    private View picture(ViewGroup card, Drawable picture) {
        ImageView image = new ImageView(activity);
        image.setImageDrawable(picture);
        card.addView(image, margins(MATCH_PARENT, dp(MAP), 12, 4));
        return image;
    }

    private void text(ViewGroup card, String text) {
        TextView paragraph = new TextView(activity);
        paragraph.setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Medium);
        paragraph.setText(text);
        card.addView(paragraph, margins(MATCH_PARENT, WRAP_CONTENT, 24, 8));
    }

    private LinearLayout.LayoutParams margins(int width, int height, int side, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(dp(side), dp(top), dp(side), dp(top));
        return params;
    }

    private int dp(int value) {
        return Math.round(value * density);
    }
}
