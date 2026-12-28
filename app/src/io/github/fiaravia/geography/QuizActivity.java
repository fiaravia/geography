package io.github.fiaravia.geography;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.transition.ChangeBounds;
import android.transition.TransitionManager;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import io.github.fiaravia.geography.Question.Answer;
import io.github.fiaravia.geography.Question.Clue;
import io.github.fiaravia.geography.Question.Grade;
import io.github.fiaravia.geography.Question.Kind;
import io.github.fiaravia.geography.Question.Practice;
import io.github.fiaravia.geography.Question.Subject;
import io.github.fiaravia.geography.World.Continent;
import io.github.fiaravia.geography.World.Country;
import io.github.fiaravia.geography.World.Item;
import io.github.fiaravia.geography.World.Place;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class QuizActivity extends Page {

    static final String DAILY = "daily";
    static final String SUGGESTIONS = "suggestions";
    static final String PLAYED = "played days";

    private static final String DAY = "daily day";
    private static final String GRADES = "grades";
    private static final int RISE = 400;
    private static final int FIRST_PIECES = 2;
    private static final int FREE_PIECES = 3;
    private static final int MOST_PIECES = 4;
    private static final float PALE = 0.15f;
    private static final int DOUBLE_TAP = 500;
    private static final int FEW = 5;
    private static final int SQUARE = 36;
    private static final int FILL = 200;

    private static final int[] OPTIONS = {
            R.id.option_1, R.id.option_2, R.id.option_3, R.id.option_4, R.id.option_5, R.id.option_6};

    private final List<Question> asked = new ArrayList<>();
    private List<Grade> grades = new ArrayList<>();

    private SharedPreferences store;
    private Pictures pictures;
    private Supplier<Question> questions;
    private Question question;
    private boolean daily;
    private long today;
    private final List<Integer> pieces = new ArrayList<>();
    private final List<Country> found = new ArrayList<>();
    private final List<String> mistakes = new ArrayList<>();
    private AnimatorSet effects = new AnimatorSet();
    private boolean fireworks;
    private View page;
    private FrameLayout pages;
    private EditText input;
    private ArrayAdapter<String> matches;
    private MapView map;
    private Button button;
    private boolean answered;
    private int room;

    private final Runnable showKeyboard = () -> getSystemService(InputMethodManager.class).showSoftInput(input, 0);

    static SharedPreferences store(Context context) {
        return context.getSharedPreferences("world", MODE_PRIVATE);
    }

    static List<Grade> dailyGrades(SharedPreferences store, long day) {
        List<Grade> grades = new ArrayList<>();
        if (store.getLong(DAY, 0) == day) {
            for (char digit : store.getString(GRADES, "").toCharArray()) {
                grades.add(Grade.values()[digit - '0']);
            }
        }
        return grades;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.quiz);
        store = store(this);
        pictures = new Pictures(this);
        room = getResources().getDisplayMetrics().heightPixels / 2;
        pages = findViewById(R.id.pages);
        pages.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (keyboard() > 0) {
                room = bottom - top;
                view.post(() -> resize(ViewGroup.LayoutParams.MATCH_PARENT));
            }
        });
        findViewById(R.id.share).setOnClickListener(view -> share());
        findViewById(R.id.done).setOnClickListener(view -> finish());

        daily = getIntent().getBooleanExtra(DAILY, false);
        setTitle(daily ? R.string.daily : R.string.practice);
        findViewById(R.id.progress).setVisibility(daily ? View.VISIBLE : View.GONE);
        if (daily) {
            resumeDaily();
        } else {
            questions = new Practice(World.get(this), PracticeActivity.subject(store),
                    PracticeActivity.answer(store))::next;
        }
        next();
    }

    private void resumeDaily() {
        today = LocalDate.now().toEpochDay();
        grades = dailyGrades(store, today);
        Iterator<Question> challenge = Question.daily(World.get(this), today).iterator();
        while (asked.size() < grades.size()) {
            asked.add(challenge.next());
        }
        questions = challenge::next;
    }

    private void next() {
        effects.end();
        int count = Question.DAILY;
        ViewGroup progress = findViewById(R.id.progress);
        progress.setContentDescription(getString(R.string.progress, Math.min(asked.size() + 1, count), count));
        for (int i = 0; i < progress.getChildCount(); i++) {
            progress.getChildAt(i).setAlpha(i <= asked.size() ? 1 : PALE);
        }
        View last = page;
        if (daily && asked.size() == count) {
            showResults();
        } else {
            question = questions.get();
            showQuestion();
        }
        if (last != null) {
            Effects.slide(last, page, () -> pages.removeView(last));
        }
    }

    private void showQuestion() {
        boolean first = page == null;
        page = getLayoutInflater().inflate(R.layout.question, pages, false);
        pages.addView(page);
        answered = false;
        pieces.clear();
        found.clear();
        mistakes.clear();
        button = page.findViewById(R.id.button);
        button.setOnClickListener(view -> proceed());
        page.findViewById(R.id.next).setOnClickListener(view -> next());
        Continent continent = question.initial == null ? null : question.initial.continent;
        setText(R.id.prompt, switch (question.kind.clue) {
            case SHORE -> getString(question.kind.text, direction(), question.other.capital());
            case SHAPE -> getString(question.kind.text, change());
            case GROUP -> getString(question.kind.text, question.wanted.size());
            case LETTER -> getString(continent == null ? question.kind.text : R.string.letter_in_continent,
                    question.wanted.size(), question.initial.name(),
                            continent == null ? "" : getString(continent.title));
            default -> getString(question.kind.text);
        });
        showClue();
        setUpInput();
        map = page.findViewById(R.id.map);
        map.setVisibility(question.kind.answer == Answer.MAP ? View.VISIBLE : View.GONE);
        map.setOnClickListener(view -> button.setText(R.string.answer));
        map.ask(question.asksForSpot());
        page.findViewById(R.id.options).setVisibility(question.options.isEmpty() ? View.GONE : View.VISIBLE);
        for (int i = 0; i < OPTIONS.length; i++) {
            showOption(page.findViewById(OPTIONS[i]), i);
        }
        if (question.isTyped() || question.kind.clue == Clue.SIZE) {
            resize(room);
        }
        if (question.isTyped()) {
            input.requestFocus();
            input.postDelayed(showKeyboard, first ? 0 : Effects.SLIDE);
        }
    }

    private void resize(int height) {
        View view = page.findViewById(R.id.question);
        if (!answered && view.getLayoutParams().height != height) {
            view.getLayoutParams().height = height;
            view.requestLayout();
        }
    }

    @SuppressWarnings("deprecation")
    private int keyboard() {
        WindowInsets insets = pages.getRootWindowInsets();
        return insets.getSystemWindowInsetBottom() - insets.getStableInsetBottom();
    }

    private void setUpInput() {
        input = page.findViewById(R.id.input);
        page.findViewById(R.id.field).setVisibility(question.isTyped() ? View.VISIBLE : View.GONE);
        button.setVisibility(question.isTyped() ? View.GONE : View.VISIBLE);
        ImageButton send = page.findViewById(R.id.send);
        send.setOnClickListener(view -> proceed());
        input.setHint(question.wanted.size() > 1 ? getString(R.string.country_of, 1, question.wanted.size())
                : getString(question.kind.answer == Answer.NAME
                        ? question.kind.subject.title : question.kind.answer.title));
        matches = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        ListView list = page.findViewById(R.id.matches);
        boolean suggesting = question.isTyped() && question.kind.clue != Clue.LETTER
                && store.getBoolean(SUGGESTIONS, false);
        list.setVisibility(suggesting ? View.VISIBLE : View.GONE);
        list.setAdapter(matches);
        list.setOnItemClickListener((parent, view, position, id) -> answer(matches.getItem(position)));
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL) {
                    hideKeyboard();
                }
            }

            @Override
            public void onScroll(AbsListView view, int first, int visible, int total) {
            }
        });
        input.setOnEditorActionListener((view, action, event) -> {
            if (input.length() > 0) {
                proceed();
            }
            return true;
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                send.setImageResource(text.length() > 0 ? R.drawable.send : R.drawable.skip);
                send.setContentDescription(getString(text.length() > 0 ? R.string.answer : R.string.skip));
                matches.clear();
                matches.addAll(question.suggestions(text.toString()));
                list.setSelection(0);
            }
        });
        matches.addAll(question.suggestions(""));
    }

    private void proceed() {
        if (question.asksForSpot()) {
            answer(map.pin());
        } else if (question.kind.answer == Answer.MAP) {
            answer(map.selected(), map);
        } else {
            answer(input.getText().toString().trim());
        }
    }

    private void showOption(ImageView view, int index) {
        boolean used = index < question.options.size();
        ((View) view.getParent()).setVisibility(used ? View.VISIBLE : View.GONE);
        if (used) {
            Country option = question.options.get(index);
            boolean flags = question.kind.answer == Answer.FLAG;
            boolean named = question.kind.clue == Clue.SIZE;
            view.setImageDrawable(flags ? pictures.flag(option)
                    : named ? pictures.named(option, option) : pictures.shape(option));
            view.setContentDescription(named ? option.name() : getString(flags ? R.string.flag : R.string.shape));
            view.setOnClickListener(clicked -> answer(option, view));
        }
    }

    private void showClue() {
        Country country = question.country;
        if (question.kind.clue == Clue.PIECES) {
            pieces.addAll(question.pieces.subList(0, FIRST_PIECES));
            page.findViewById(R.id.clue_picture).setOnTouchListener(this::uncover);
        }
        Drawable picture = switch (question.kind.clue) {
            case FLAG -> pictures.flag(country);
            case PIECES -> pictures.pieces(country, pieces);
            case SHAPE -> pictures.shape(country, question.mirrored, question.degrees);
            case COAST -> pictures.coast(country);
            case SUBDIVISIONS -> pictures.subdivisions(country, question.pieces, false);
            case GROUP -> pictures.group(question.wanted, found, List.of(), false);
            case WATER -> pictures.waters(country);
            case SHORE -> pictures.city(question.other.seat, false, question.west ? -1 : 1);
            case PLACE -> question.kind.subject == Subject.CITY ? pictures.city(question.place, false, 0) : null;
            default -> null;
        };
        String text = switch (question.kind.clue) {
            case NAME -> country.name();
            case LOCAL_NAME -> country.localName;
            case OLD_NAME -> country.oldName;
            case CAPITAL -> country.capital();
            case FACT -> country.fact;
            case NEIGHBORS -> list(country.neighbors);
            case PLACE_NAME -> question.place.name();
            default -> "";
        };
        MapView clue = page.findViewById(R.id.clue_map);
        clue.setVisibility(picture == null && text.isEmpty() ? View.VISIBLE : View.GONE);
        if (question.kind.clue == Clue.LETTER) {
            View names = page.findViewById(R.id.found);
            names.setVisibility(View.VISIBLE);
            ((LinearLayout.LayoutParams) names.getLayoutParams()).weight = question.wanted.size() > FEW ? 1 : 0.5f;
            clue.collect(question.initial.continent);
        } else if (question.kind == Kind.ISLAND_TO_NAME) {
            clue.approach(question.place);
        } else if (question.kind.clue == Clue.PLACE && picture == null) {
            clue.show(question.place);
        }
        page.findViewById(R.id.clue).setVisibility(question.kind.clue == Clue.SIZE ? View.GONE : View.VISIBLE);
        setPicture(R.id.clue_picture, picture);
        setText(R.id.clue_text, text);
    }

    private boolean uncover(View view, MotionEvent touch) {
        int piece = pictures.piece((ImageView) view, touch.getX(), touch.getY());
        boolean allowed = !answered && pieces.size() < MOST_PIECES;
        if (allowed && touch.getAction() == MotionEvent.ACTION_UP && piece >= 0 && !pieces.contains(piece)) {
            pieces.add(piece);
            setPicture(R.id.clue_picture, pictures.pieces(question.country, pieces));
        }
        return true;
    }

    private boolean countsHalf() {
        return pieces.size() > FREE_PIECES;
    }

    private String direction() {
        return getString(question.west ? R.string.west : R.string.east);
    }

    private String change() {
        return getString(!question.rotated ? R.string.mirrored
                : question.mirrored ? R.string.rotated_mirrored : R.string.rotated);
    }

    private String list(List<Country> countries) {
        return String.join(", ", CountryPage.names(this, countries));
    }

    private void answer(String text) {
        if (question.wanted.size() > 1) {
            collect(text);
        } else {
            answer(question.isTyped() ? question.find(text, found) : null, text, page.findViewById(R.id.field));
        }
    }

    private void collect(String text) {
        if (answered) {
            return;
        }
        int before = found.size();
        if (!text.isEmpty()) {
            input.setText("");
            View send = page.findViewById(R.id.send);
            send.setClickable(false);
            send.postDelayed(() -> send.setClickable(true), DOUBLE_TAP);
            count((Country) question.find(text, found), text);
        }
        View field = page.findViewById(R.id.field);
        boolean failed = mistakes.size() > Question.MISTAKES;
        if (text.isEmpty() || found.size() == question.wanted.size() || failed) {
            Grade grade = failed ? Grade.WRONG : question.grade(found.size());
            answer(grade, getString(switch (grade) {
                case RIGHT -> R.string.right;
                case CLOSE -> R.string.close_grade;
                case WRONG -> found.isEmpty() && mistakes.isEmpty() ? R.string.skipped : R.string.wrong_grade;
            }), found, text.isEmpty(), field);
        } else if (found.size() == before) {
            Effects.shake(field, false).start();
        }
    }

    private void count(Country chosen, String text) {
        String name = chosen == null ? text : chosen.name();
        boolean again = found.contains(chosen);
        if (question.wanted.contains(chosen) && !again) {
            found.add(chosen);
        }
        int count = question.wanted.size();
        String next = getString(R.string.country_of, Math.min(found.size() + 1, count), count);
        if (again) {
            setHint(getString(R.string.already_found, name), next);
        } else if (found.contains(chosen)) {
            input.setHint(next);
        } else if (chosen == null || question.isMistake(text, chosen)) {
            mistakes.add(name);
            setHint(getString(R.string.mistake, name), getString(R.string.no_mistakes));
        } else if (question.isMistake(name, chosen)) {
            setHint(getString(R.string.called_here, name), next);
        } else {
            setHint(getString(R.string.counts_here, name, getString(chosen.continents.get(0).title)), next);
        }
        showFound(false);
    }

    private void setHint(String text, String shorter) {
        input.setHint(input.getPaint().measureText(text) > input.getWidth() ? shorter : text);
    }

    private void showFound(boolean whole) {
        if (question.kind.clue == Clue.GROUP) {
            List<Country> wrong = World.get(this).countries.stream()
                    .filter(each -> !whole && mistakes.contains(each.name())).collect(Collectors.toList());
            setPicture(R.id.clue_picture, pictures.group(question.wanted, found, wrong, whole));
        } else {
            MapView clue = page.findViewById(R.id.clue_map);
            clue.collect(whole ? question.wanted : found, found).start();
            TextView names = page.findViewById(R.id.found);
            names.setText(found.stream().map(Country::name).collect(Collectors.joining(", ")));
        }
    }

    private void answer(Country chosen, View view) {
        answer(chosen, chosen == null ? "" : chosen.name(), view);
    }

    private void answer(Item chosen, String given, View view) {
        Grade grade = question.grade(chosen);
        answer(grade, switch (grade) {
            case RIGHT -> getString(countsHalf() ? R.string.right_half : R.string.right);
            case CLOSE -> getString(R.string.close, given);
            case WRONG -> given.isEmpty() ? getString(R.string.skipped) : getString(R.string.wrong, given);
        }, grade == Grade.RIGHT && chosen instanceof Country country ? List.of(country) : List.of(),
                given.isEmpty(), view);
    }

    private void answer(float[] pin) {
        if (pin == null) {
            answer(Grade.WRONG, getString(R.string.skipped), List.of(), true, map);
            return;
        }
        Grade grade = question.grade(pin[0], pin[1]);
        long distance = Math.max(1, Math.round(question.place.distance(pin[0], pin[1]) / 10)) * 10;
        answer(grade, switch (grade) {
            case RIGHT -> question.isNear(pin[0], pin[1]) ? getString(R.string.right)
                    : getString(R.string.right_country, distance);
            case CLOSE -> getString(R.string.close_spot, distance);
            case WRONG -> getString(R.string.wrong_spot, distance);
        }, grade == Grade.RIGHT && !question.kind.isAboutPlace() ? List.of(question.country) : List.of(), false, map);
    }

    private void answer(Grade grade, String verdict, List<Country> right, boolean skipped, View view) {
        if (answered) {
            return;
        }
        answered = true;
        asked.add(question);
        Grade score = grade == Grade.RIGHT && countsHalf() ? Grade.CLOSE : grade;
        Badge.count(this, right, score == Grade.RIGHT ? question.kind.subjects() : Set.of());
        if (daily) {
            grades.add(score);
            String digits = grades.stream().map(each -> "" + each.ordinal()).collect(Collectors.joining());
            store.edit().putLong(DAY, today).putString(GRADES, digits).apply();
            if (grades.size() == Question.DAILY) {
                Set<String> days = new HashSet<>(store.getStringSet(PLAYED, Set.of()));
                days.add("" + today);
                store.edit().putStringSet(PLAYED, days).apply();
            }
        }
        List<Animator> steps = new ArrayList<>();
        if (grade == Grade.RIGHT) {
            steps.add(Effects.check(view, pictures.check()));
        } else if (!skipped) {
            steps.add(Effects.shake(view, grade == Grade.WRONG));
        }
        showResult(verdict);
        steps.add(rise());
        if (grade == Grade.RIGHT) {
            if (question.kind.colorsMap()) {
                MapView where = page.findViewById(R.id.place);
                steps.add(where.spread());
            }
            steps.add(celebrate());
        }
        effects = new AnimatorSet();
        effects.playSequentially(steps);
        effects.start();
    }

    private void showResult(String verdict) {
        Country country = question.country;
        Place place = question.place;
        boolean about = question.kind.isAboutPlace();
        setText(R.id.verdict, verdict);
        setPicture(R.id.flag, pictures.flag(country));
        page.findViewById(R.id.flag).setVisibility(showsFlag() ? View.VISIBLE : View.GONE);
        if (question.wanted.size() > 1) {
            showCountries();
        } else {
            setText(R.id.name, about ? place.name() : country.name());
            setText(R.id.capital, about ? list(place.countries) : country.capital());
            setText(R.id.fact, about ? "" : fact());
        }
        page.findViewById(R.id.result).setAccessibilityPaneTitle(verdict);
        showPlace(page.findViewById(R.id.place));
    }

    private void showCountries() {
        setText(R.id.name, getString(R.string.found, found.size(), question.wanted.size()));
        setText(R.id.capital, mistakes.isEmpty() ? ""
                : getString(R.string.also_answered,
                        CountryPage.list(this, mistakes.stream().distinct().collect(Collectors.toList()))));
        setText(R.id.fact, "");
        ViewGroup rows = page.findViewById(R.id.rows);
        rows.setVisibility(View.VISIBLE);
        Stream.concat(found.stream(), question.wanted.stream()).distinct().forEach(country ->
                addRow(rows, pictures.flag(country), country.name(), country.capital(),
                        found.contains(country) ? Grade.RIGHT : Grade.WRONG));
    }

    private String names(List<Country> countries) {
        return CountryPage.list(this, CountryPage.names(this, countries));
    }

    private boolean showsFlag() {
        boolean shared = question.place != null && question.place.countries.size() > 1;
        return question.wanted.size() == 1 && question.kind.subject.compareTo(Subject.ISLAND) <= 0 && !shared
                || question.kind.clue == Clue.WATER;
    }

    private Animator rise() {
        ViewGroup content = page.findViewById(R.id.question);
        View clue = page.findViewById(question.kind.clue == Clue.SIZE ? R.id.options : R.id.clue);
        View result = page.findViewById(R.id.result);
        int height = pages.getHeight() + keyboard();
        int excess = question.isTyped() && clue.getBottom() > height / 2 ? content.getHeight() - room : 0;
        int top = clue.getBottom() - excess;
        FrameLayout.LayoutParams place = (FrameLayout.LayoutParams) result.getLayoutParams();
        place.topMargin = top;
        place.height = height - top;
        result.setTranslationY(pages.getHeight() - top);
        result.setVisibility(View.VISIBLE);
        Animator rise = ObjectAnimator.ofFloat(result, View.TRANSLATION_Y, 0).setDuration(RISE);
        rise.setInterpolator(new DecelerateInterpolator());
        rise.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationStart(Animator animation) {
                TransitionManager.beginDelayedTransition(content, new ChangeBounds().setDuration(RISE));
                content.getLayoutParams().height = content.getHeight() - excess;
                content.requestLayout();
                hideKeyboard();
                complete();
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                for (int i = content.indexOfChild(clue) + 1; i < content.getChildCount(); i++) {
                    View covered = content.getChildAt(i);
                    covered.setVisibility(covered.getVisibility() == View.GONE ? View.GONE : View.INVISIBLE);
                }
            }
        });
        return rise;
    }

    private void complete() {
        if (question.kind.clue == Clue.SIZE) {
            Country one = question.options.get(0);
            Country other = question.options.get(1);
            setPicture(OPTIONS[0], pictures.named(one, other));
            setPicture(OPTIONS[1], pictures.named(other, one));
        } else if (question.kind.clue == Clue.SUBDIVISIONS) {
            setPicture(R.id.clue_picture, pictures.subdivisions(question.country, question.pieces, true));
        } else if (question.wanted.size() > 1) {
            showFound(true);
        }
    }

    private Animator celebrate() {
        AnimatorSet effect = new AnimatorSet();
        effect.playTogether(Effects.pop(page.findViewById(showsFlag() ? R.id.flag : R.id.name)),
                Effects.party(getWindow().getDecorView(), question.wanted, fireworks));
        fireworks = !fireworks;
        return effect;
    }

    private void showPlace(MapView view) {
        view.setVisibility(question.kind.clue == Clue.LETTER ? View.GONE : View.VISIBLE);
        if (question.kind.isAboutPlace()) {
            view.show(question.place);
        } else if (question.wanted.size() > 1) {
            view.show(question.wanted, found);
        } else {
            view.show(question.country);
        }
        if (question.kind.clue == Clue.SHORE) {
            Country start = question.other;
            view.trace(start.seat, question.west ? -start.west.way() : start.east.way());
        }
        if (question.asksForSpot() && map.pin() != null) {
            view.mark(map.pin());
        }
    }

    private String fact() {
        Country country = question.country;
        return switch (question.kind.clue) {
            case OLD_NAME -> getString(R.string.old_name, country.oldName);
            case SIZE -> getString(R.string.size, (double) country.area / question.other.area, question.other.name());
            case SHORE -> getString(R.string.shore, direction(), question.other.capital());
            default -> country.fact;
        };
    }

    private void hideKeyboard() {
        input.removeCallbacks(showKeyboard);
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(), 0);
    }

    private void showResults() {
        page = findViewById(R.id.results_page);
        page.setVisibility(View.VISIBLE);
        long right = grades.stream().filter(grade -> grade == Grade.RIGHT).count();
        setText(R.id.summary, getString(R.string.summary, right, grades.size()));
        ViewGroup squares = page.findViewById(R.id.squares);
        ViewGroup answers = page.findViewById(R.id.answers);
        float density = getResources().getDisplayMetrics().density;
        List<Animator> steps = new ArrayList<>();
        for (int i = 0; i < grades.size(); i++) {
            Grade grade = grades.get(i);
            ImageView square = new ImageView(this);
            Drawable fill = new ClipDrawable(pictures.square(grade), Gravity.BOTTOM, ClipDrawable.VERTICAL);
            square.setImageDrawable(new LayerDrawable(new Drawable[]{pictures.square(Grade.WRONG), fill}));
            steps.add(ObjectAnimator.ofInt(fill, "level", 0, 10000).setDuration(FILL));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Math.round(SQUARE * density),
                    Math.round(SQUARE * density));
            size.setMargins(Math.round(4 * density), 0, Math.round(4 * density), 0);
            squares.addView(square, size);
            Question each = asked.get(i);
            if (each.wanted.size() > 1) {
                Consumer<MapView> showing = map -> map.show(each.wanted, each.wanted);
                String title = getString(R.string.number_of_countries, each.wanted.size());
                View row = addRow(answers, CountryPage.picture(this, showing), title, names(each.wanted), grade);
                StudyActivity.shorten(row);
                CountryPage.onTap(row, view -> showCard(title, names(each.wanted), CountryPage.large(this, showing)));
            } else if (each.kind.isAboutPlace()) {
                Place place = each.place;
                String where = CountryPage.where(this, place);
                View row = addRow(answers, CountryPage.picture(this, pictures, place), place.name(), where, grade);
                CountryPage.onTap(row, view -> showCard(place.name(), (where + "\n" + place.about).strip(),
                        CountryPage.large(this, pictures, place)));
            } else {
                Country country = each.country;
                View row = addRow(answers, pictures.flag(country), country.name(), country.capital(), grade);
                CountryPage.onTap(row, view -> StudyActivity.visit(this, country));
            }
        }
        effects = new AnimatorSet();
        effects.playSequentially(steps);
        effects.setStartDelay(Effects.SLIDE);
        effects.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                BadgesActivity.showNew(QuizActivity.this);
            }
        });
        effects.start();
    }

    private void showCard(String title, String text, Drawable picture) {
        Sheet card = new Sheet(this);
        card.add(title, text, picture);
        card.show();
    }

    private View addRow(ViewGroup rows, Drawable picture, String title, String line, Grade grade) {
        View row = CountryPage.addRow(this, rows, picture, title, line);
        ImageView mark = row.findViewById(R.id.check);
        mark.setImageDrawable(pictures.square(grade));
        mark.setContentDescription(getString(switch (grade) {
            case RIGHT -> R.string.right;
            case CLOSE -> R.string.close_grade;
            case WRONG -> R.string.wrong_grade;
        }));
        mark.setVisibility(View.VISIBLE);
        return row;
    }

    private void share() {
        String date = Language.date(this, LocalDate.ofEpochDay(today), "MMMMd");
        String squares = grades.stream().map(grade -> grade.square).collect(Collectors.joining());
        Intent intent = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, getString(R.string.shared_result, date, squares));
        startActivity(Intent.createChooser(intent, null));
    }

    private void setText(int id, String text) {
        TextView view = page.findViewById(id);
        view.setText(text);
        view.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void setPicture(int id, Drawable picture) {
        ImageView view = page.findViewById(id);
        view.setImageDrawable(picture);
    }
}
