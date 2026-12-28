package io.github.fiaravia.geography;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import io.github.fiaravia.geography.Badge.Level;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class BadgesActivity extends Page {

    private static final int TINY = 28;
    private static final int STEP = 40;
    private static final int SMALL = 60;
    private static final int LARGE = 96;
    private static final int PAUSE = 400;
    private static final float LATER = 0.7f;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.badges);
        setTitle(R.string.badges);
        MapView.prepare(this);
        Pictures pictures = new Pictures(this);
        LinearLayout counts = findViewById(R.id.counts);
        Stream.of(Level.values()).skip(1).sorted(Comparator.reverseOrder()).forEach(level -> {
            ImageView coin = new ImageView(this);
            coin.setImageDrawable(pictures.coin(level));
            counts.addView(coin, dp(TINY), dp(TINY));
            TextView count = new TextView(this);
            count.setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Medium);
            count.setPadding(dp(8), 0, dp(level == Level.WOOD ? 0 : 24), 0);
            count.setText(getString(R.string.number, Badge.count(this, level)));
            counts.addView(count);
        });
        ViewGroup page = findViewById(R.id.page);
        addCard(page, R.string.categories, Badge.subjects(this), 4);
        addCard(page, R.string.continents, Badge.continents(this), 3);
        View share = findViewById(R.id.share);
        share.setVisibility(Badge.all(this).stream().allMatch(badge -> badge.level() == Level.NONE)
                ? View.GONE : View.VISIBLE);
        share.setOnClickListener(view -> SharedPicture.send(this, pictures.collection(), getString(R.string.badges),
                getString(R.string.app_name)));
    }

    private void addCard(ViewGroup page, int title, List<Badge> badges, int columns) {
        ViewGroup card = (ViewGroup) getLayoutInflater().inflate(R.layout.card, page, false);
        TextView heading = card.findViewById(R.id.heading);
        heading.setText(title);
        addCoins(this, card, badges, columns, SMALL);
        page.addView(card);
    }

    static boolean showNew(Activity activity) {
        activity.getWindow().getDecorView().postDelayed(() -> {
            if (activity.hasWindowFocus() && Badge.hasNew(activity)) {
                List<Badge> badges = Badge.takeNew(activity);
                int count = badges.size();
                Sheet sheet = count == 1 ? card(activity, badges.get(0)) : new Sheet(activity);
                if (count > 1) {
                    addCoins(activity, sheet.content, badges, count == 4 ? 2 : Math.min(count, 3), LARGE);
                }
                sheet.setHeading(activity.getResources().getQuantityString(R.plurals.new_badges, count, count));
                sheet.show();
            }
        }, PAUSE);
        return Badge.hasNew(activity);
    }

    static void show(Activity activity, Badge badge) {
        card(activity, badge).show();
    }

    private static Sheet card(Activity activity, Badge badge) {
        Pictures pictures = new Pictures(activity);
        Sheet sheet = new Sheet(activity);
        View view = sheet.getLayoutInflater().inflate(R.layout.badge, sheet.content, false);
        ImageView coin = view.findViewById(R.id.coin);
        coin.setImageDrawable(pictures.coin(badge));
        TextView name = view.findViewById(R.id.name);
        name.setText(badge.name());
        TextView line = view.findViewById(R.id.line);
        line.setText(badge.about());
        GridLayout steps = view.findViewById(R.id.steps);
        Stream.of(Level.values()).skip(1).forEach(level -> {
            boolean earned = level.compareTo(badge.level()) <= 0;
            addCoin(steps, pictures.coin(earned ? level : Level.NONE), STEP, badge.needs(level), earned);
        });
        sheet.content.addView(view);
        if (badge.continent != null) {
            addCoins(activity, sheet.content, badge.countries().stream()
                    .sorted(Comparator.comparing(Badge::level).reversed()
                            .thenComparing(Badge::name, Language.order(activity)))
                    .collect(Collectors.toList()), 4, SMALL);
        }
        if (badge.level() != Level.NONE) {
            sheet.setAction(R.string.share, () -> SharedPicture.send(activity, pictures.card(badge), badge.name(),
                    activity.getString(R.string.shared_badge, badge.name(),
                            Language.inside(activity, badge.level().title))));
        }
        return sheet;
    }

    private static void addCoins(Activity activity, ViewGroup card, List<Badge> badges, int columns, int size) {
        Pictures pictures = new Pictures(activity);
        GridLayout grid = new GridLayout(activity);
        grid.setColumnCount(columns);
        for (Badge badge : badges) {
            View cell = addCoin(grid, pictures.coin(badge), size, badge.name(), badge.level() != Level.NONE);
            cell.setOnClickListener(view -> show(activity, badge));
        }
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        int margin = Math.round(12 * activity.getResources().getDisplayMetrics().density);
        place.setMargins(margin, 0, margin, 0);
        card.addView(grid, place);
    }

    private static View addCoin(GridLayout grid, Drawable coin, int size, String words, boolean earned) {
        DisplayMetrics screen = grid.getResources().getDisplayMetrics();
        View cell = LayoutInflater.from(grid.getContext()).inflate(R.layout.neighbor, grid, false);
        ImageView image = cell.findViewById(R.id.picture);
        image.getLayoutParams().height = Math.round(size * screen.density);
        image.setImageDrawable(coin);
        TextView title = cell.findViewById(R.id.title);
        title.setText(words);
        title.setAlpha(earned ? 1 : LATER);
        grid.addView(cell);
        return cell;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
