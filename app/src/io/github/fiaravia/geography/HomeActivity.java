package io.github.fiaravia.geography;

import android.animation.Animator;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import io.github.fiaravia.geography.World.Country;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class HomeActivity extends Page {

    private static final int PAUSE = 400;

    private SharedPreferences store;
    private Pictures pictures;
    private long today;
    private MapView map;
    private Map<Country, Integer> shown = Map.of();
    private Animator spread = new ValueAnimator();

    @Override
    protected void attachBaseContext(Context base) {
        OldApp.takeOver(base);
        super.attachBaseContext(base);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.home);
        store = QuizActivity.store(this);
        pictures = new Pictures(this);
        today = LocalDate.now().toEpochDay();
        findViewById(R.id.bell).setOnClickListener(view -> toggleReminder());
        findViewById(R.id.badges).setOnClickListener(view -> startActivity(new Intent(this, BadgesActivity.class)));
        findViewById(R.id.menu).setOnClickListener(this::showMenu);
        findViewById(R.id.play).setOnClickListener(view -> playDaily());
        findViewById(R.id.practice).setOnClickListener(view -> startActivity(new Intent(this, PracticeActivity.class)));
        findViewById(R.id.study).setOnClickListener(view -> startActivity(new Intent(this, StudyActivity.class)));
        new Thread(() -> {
            MapView.prepare(this);
            Country country = Question.countryOfTheDay(World.get(this), today);
            runOnUiThread(() -> {
                map = new MapView(this, null);
                map.setContentDescription(getString(R.string.map));
                ViewGroup frame = findViewById(R.id.map);
                frame.addView(map);
                findViewById(R.id.world).animate().alpha(1);
                showFact(country);
                showNews();
            });
        }).start();
    }

    private void toggleReminder() {
        String permission = "android.permission.POST_NOTIFICATIONS";
        boolean first = !Reminder.isWanted(this);
        Reminder.want(this, !Reminder.isOn(this));
        if (Reminder.isAllowed(this) || !Reminder.isWanted(this)) {
            showReminder();
            tellReminder();
        } else if (Build.VERSION.SDK_INT >= 33 && (first || shouldShowRequestPermissionRationale(permission))) {
            requestPermissions(new String[]{permission}, 0);
        } else {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (Reminder.isOn(this)) {
            tellReminder();
        }
    }

    private void showReminder() {
        findViewById(R.id.bell).setSelected(Reminder.isOn(this));
        Reminder.plan(this);
    }

    private void tellReminder() {
        String time = DateFormat.getTimeFormat(this).format(new Date(Reminder.next()));
        Toast.makeText(this, Reminder.isOn(this) ? getString(R.string.reminder_on, time)
                : getString(R.string.reminder_off), Toast.LENGTH_LONG).show();
    }

    private void showMenu(View button) {
        PopupMenu popup = new PopupMenu(this, button);
        popup.getMenu().add(R.string.suggestions)
                .setCheckable(true)
                .setChecked(store.getBoolean(QuizActivity.SUGGESTIONS, false))
                .setOnMenuItemClickListener(item -> {
                    item.setChecked(!item.isChecked());
                    store.edit().putBoolean(QuizActivity.SUGGESTIONS, item.isChecked()).apply();
                    return true;
                });
        if (Language.all(this).size() > 1) {
            popup.getMenu().add(R.string.language).setOnMenuItemClickListener(item -> {
                chooseLanguage();
                return true;
            });
        }
        popup.getMenu().add(R.string.credits).setOnMenuItemClickListener(item -> {
            showCredits();
            return true;
        });
        popup.show();
    }

    private void chooseLanguage() {
        List<String> codes = new ArrayList<>(Language.all(this));
        codes.add(0, "");
        String[] titles = codes.stream()
                .map(code -> code.isEmpty() ? getString(R.string.phone_language) : Language.title(code))
                .toArray(String[]::new);
        new AlertDialog.Builder(this)
                .setTitle(R.string.language)
                .setSingleChoiceItems(titles, codes.indexOf(Language.chosen(this)), (dialog, index) -> {
                    dialog.dismiss();
                    Language.choose(this, codes.get(index));
                    recreate();
                })
                .show();
    }

    private void showCredits() {
        Sheet sheet = new Sheet(this);
        sheet.setHeading(getString(R.string.credits));
        sheet.add(getString(R.string.credit_borders), "Natural Earth");
        sheet.add(getString(R.string.credit_coasts), "© OpenStreetMap contributors");
        sheet.add(getString(R.string.credit_small_countries), "geoBoundaries");
        sheet.add(getString(R.string.credit_waters), "HydroSHEDS");
        sheet.add(getString(R.string.credit_others), "Resolve, Mapzen, flag-icons");
        sheet.content.setPadding(0, 0, 0, Math.round(12 * getResources().getDisplayMetrics().density));
        sheet.setAction(R.string.licenses, this::showLicenses);
        sheet.show();
    }

    private void showLicenses() {
        Sheet sheet = new Sheet(this);
        sheet.setHeading(getString(R.string.licenses));
        TextView text = (TextView) getLayoutInflater().inflate(R.layout.licenses, sheet.content, false);
        String notice = new String(World.read(this, "NOTICE.txt"), StandardCharsets.UTF_8);
        text.setText(notice.replaceAll("(?<!\n)\n(?!\n)", " ").strip());
        sheet.content.addView(text);
        sheet.show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        long before = today;
        today = LocalDate.now().toEpochDay();
        boolean finished = QuizActivity.dailyGrades(store, today).size() == Question.DAILY;
        setText(R.id.date, Language.date(this, LocalDate.ofEpochDay(today), "EEEEMMMMd"));
        setText(R.id.play, getString(finished ? R.string.daily_results : R.string.play));
        showDays(finished);
        showReminder();
        Reminder.clear(this);
        if (map != null && today != before) {
            showFact(Question.countryOfTheDay(World.get(this), today));
        }
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        showNews();
    }

    private void showNews() {
        int answered = QuizActivity.dailyGrades(store, today).size();
        boolean playing = answered > 0 && answered < Question.DAILY;
        if (map != null && hasWindowFocus() && (playing || !BadgesActivity.showNew(this))) {
            showMap();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        spread.cancel();
    }

    private void showDays(boolean finished) {
        Set<String> played = store.getStringSet(QuizActivity.PLAYED, Set.of());
        ViewGroup days = findViewById(R.id.days);
        int last = days.getChildCount() - 1;
        Locale locale = Language.of(this);
        for (int i = 0; i <= last; i++) {
            LocalDate date = LocalDate.ofEpochDay(today - last + i);
            boolean full = i < last ? played.contains("" + date.toEpochDay()) : finished;
            String name = Language.capitalize(date.getDayOfWeek().getDisplayName(TextStyle.FULL, locale), locale);
            ImageView day = (ImageView) days.getChildAt(i);
            day.setImageDrawable(pictures.day(name.substring(0, 1), full, i == last));
            day.setContentDescription(getString(full ? R.string.played : R.string.not_played, name));
        }
    }

    private void showMap() {
        Map<Country, Integer> before = shown;
        shown = map.badges(level -> getColor(level.soft));
        if (!shown.equals(before)) {
            map.show(shown);
            spread = map.spread(before);
            spread.setStartDelay(PAUSE);
            spread.start();
        }
    }

    private void showFact(Country country) {
        ImageView flag = findViewById(R.id.flag);
        flag.setImageDrawable(pictures.flag(country));
        setText(R.id.capital, country.capital());
        setText(R.id.country, country.name());
        setText(R.id.fact, country.fact);
    }

    private void setText(int id, String text) {
        TextView view = findViewById(id);
        view.setText(text);
    }

    private void playDaily() {
        startActivity(new Intent(this, QuizActivity.class).putExtra(QuizActivity.DAILY, true));
    }
}
