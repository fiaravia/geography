package io.github.fiaravia.geography;

import android.content.Context;
import android.content.Intent;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.Layout;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import io.github.fiaravia.geography.Question.Subject;
import io.github.fiaravia.geography.World.Country;
import io.github.fiaravia.geography.World.Item;
import io.github.fiaravia.geography.World.Name;
import io.github.fiaravia.geography.World.Place;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class StudyActivity extends Page {

    public static final class Visit extends StudyActivity {
    }

    private enum Rest { HIDDEN, BAR, PAGE }

    private enum Topic {
        CITIES(R.string.cities, Subject.CITY),
        WATERS(R.string.waters, Subject.RIVER, Subject.LAKE),
        SEAS(R.string.seas, Subject.SEA),
        MOUNTAINS(R.string.mountains, Subject.MOUNTAINS),
        DESERTS(R.string.deserts, Subject.DESERT),
        ISLANDS(R.string.islands, Subject.ISLAND);

        final int title;
        final List<Subject> subjects;

        Topic(int title, Subject... subjects) {
            this.title = title;
            this.subjects = List.of(subjects);
        }
    }

    private static final int TILE = 140;
    private static final int TILE_MAP_WIDTH = 170;
    private static final int TILE_MAP_HEIGHT = 96;
    private static final int SLIDE = 250;
    private static final int FLICK = 500;
    private static final String VISITED = "visited";

    private final boolean visiting = this instanceof Visit;
    private final Results results = new Results();
    private final Map<Country, Drawable> flags = new HashMap<>();
    private final List<Item> countries = new ArrayList<>();
    private final List<Item> places = new ArrayList<>();
    private Pictures pictures;
    private EditText input;
    private ImageButton search;
    private ImageButton layers;
    private View panel;
    private boolean searching;
    private boolean choosing;
    private Topic topic;
    private Set<Country> studied = Set.of();
    private ViewGroup sheet;
    private GradientDrawable shape;
    private float round;
    private final float[] corners = new float[8];
    private final List<CountryPage> pages = new ArrayList<>();
    private Rest rest = Rest.HIDDEN;
    private ImageView flyingFlag;
    private TextView flyingName;
    private boolean flying;
    private boolean dragging;
    private float downY;
    private float dragStart;
    private VelocityTracker speed;
    private int slop;
    private MapView map;
    private Object closer;

    static void visit(Context context, Country country) {
        context.startActivity(new Intent(context, Visit.class)
                .putExtra(VISITED, World.get(context).countries.indexOf(country)));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.study);
        pictures = new Pictures(this);
        input = findViewById(R.id.input);
        search = findViewById(R.id.search);
        layers = findViewById(R.id.layers);
        panel = findViewById(R.id.topics);
        ListView list = findViewById(R.id.results);
        list.setAdapter(results);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Object item = results.getItem(position);
            choose(item);
            if (item instanceof Country country) {
                push(country);
            }
        });
        slop = ViewConfiguration.get(this).getScaledTouchSlop();
        sheet = findViewById(R.id.sheet);
        shape = (GradientDrawable) sheet.getBackground().mutate();
        round = shape.getCornerRadii()[0];
        flyingFlag = new ImageView(this);
        flyingName = new TextView(this);
        for (View each : List.of(flyingFlag, flyingName)) {
            each.setPivotX(0);
            each.setPivotY(0);
        }
        View bar = findViewById(R.id.bar);
        bar.setOnClickListener(view -> push(map.selected()));
        bar.setOnTouchListener(this::drag);
        sheet.findViewById(R.id.handle).setOnTouchListener(this::drag);
        sheet.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top != oldBottom - oldTop && !dragging) {
                place(y(rest));
            }
        });
        input.setOnFocusChangeListener((view, focused) -> {
            if (focused) {
                openSearch();
            }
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
                results.filter(text.toString());
            }
        });
        input.setOnEditorActionListener((view, action, event) -> {
            results.first().ifPresent(this::choose);
            return true;
        });
        search.setOnClickListener(view -> {
            if (searching) {
                closeSearch();
            } else {
                input.requestFocus();
                getSystemService(InputMethodManager.class).showSoftInput(input, 0);
            }
        });
        layers.setOnClickListener(view -> showPanel(true));
        findViewById(R.id.leave).setOnClickListener(view -> {
            if (searching) {
                closeSearch();
            }
            showTopic(null);
        });
        findViewById(R.id.scrim).setOnClickListener(view -> showPanel(false));
        pullDown(panel.findViewById(R.id.handle), panel, away -> showPanel(!away));
        if (visiting) {
            for (int id : new int[]{R.id.map, R.id.field, R.id.layers, R.id.bar}) {
                findViewById(id).setVisibility(View.GONE);
            }
        }
        new Thread(() -> {
            MapView.prepare(this);
            runOnUiThread(this::start);
        }).start();
    }

    private void start() {
        World world = World.get(this);
        map = new MapView(this, null);
        if (visiting) {
            push(world.countries.get(getIntent().getIntExtra(VISITED, 0)));
            return;
        }
        map.setContentDescription(getString(R.string.map));
        map.setOnClickListener(view -> showSelection());
        ViewGroup frame = findViewById(R.id.map);
        frame.addView(map);
        studied = CountryPage.studied(this);
        map.browse(studied);
        countries.addAll(world.countries);
        countries.sort(Comparator.comparing(Item::name, Language.order(this)));
        GridLayout tiles = findViewById(R.id.tiles);
        for (Topic each : Topic.values()) {
            View tile = getLayoutInflater().inflate(R.layout.tile, tiles, false);
            tile.getLayoutParams().height = dp(TILE);
            ImageView image = tile.findViewById(R.id.picture);
            image.setImageDrawable(PracticeActivity.example(this, pictures, each.subjects.get(0), dp(TILE_MAP_WIDTH),
                    dp(TILE_MAP_HEIGHT)));
            TextView title = tile.findViewById(R.id.title);
            title.setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Medium);
            title.setText(each.title);
            tile.setForegroundGravity(Gravity.TOP | Gravity.END);
            tile.setOnClickListener(view -> showTopic(topic == each ? null : each));
            tiles.addView(tile);
        }
        results.filter(input.getText().toString());
    }

    private void openSearch() {
        searching = true;
        results.filter(input.getText().toString());
        findViewById(R.id.results).setVisibility(View.VISIBLE);
        search.setImageResource(R.drawable.close);
        search.setContentDescription(getString(R.string.close_search));
        showSelection();
        listenForBack();
    }

    private void closeSearch() {
        searching = false;
        input.setText("");
        input.clearFocus();
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(), 0);
        findViewById(R.id.results).setVisibility(View.GONE);
        search.setImageResource(R.drawable.search);
        search.setContentDescription(getString(R.string.search));
        showSelection();
        listenForBack();
    }

    private void choose(Object item) {
        closeSearch();
        if (item instanceof Country country) {
            map.choose(country);
        } else {
            map.choose((Place) item);
        }
        showSelection();
    }

    private void showPanel(boolean show) {
        choosing = show;
        findViewById(R.id.scrim).setVisibility(show ? View.VISIBLE : View.GONE);
        panel.animate().cancel();
        if (show) {
            panel.setTranslationY(panel.getHeight());
            panel.setVisibility(View.VISIBLE);
        }
        panel.animate()
                .translationY(show ? 0 : panel.getHeight())
                .setDuration(SLIDE)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> panel.setVisibility(choosing ? View.VISIBLE : View.INVISIBLE));
        listenForBack();
    }

    private void showTopic(Topic chosen) {
        topic = chosen;
        showPanel(false);
        places.clear();
        if (topic == null) {
            map.browse(studied);
        } else {
            List<Place> shown = World.get(this).places.stream()
                    .filter(each -> topic.subjects.contains(each.subject))
                    .sorted(Comparator.comparing(each -> each.countries.get(0).seat != each))
                    .collect(Collectors.toList());
            map.browse(shown);
            places.addAll(shown);
            places.sort(Comparator.comparing(Item::name, Language.order(this)));
        }
        input.setHint(topic == null ? getString(R.string.search)
                : getString(R.string.search_in, Language.inside(this, topic.title)));
        findViewById(R.id.leave).setVisibility(topic == null ? View.GONE : View.VISIBLE);
        GridLayout tiles = findViewById(R.id.tiles);
        for (int i = 0; i < tiles.getChildCount(); i++) {
            tiles.getChildAt(i).setForeground(Topic.values()[i] == topic ? getDrawable(R.drawable.checked) : null);
        }
        showSelection();
        listenForBack();
    }

    private void showSelection() {
        Country country = map == null || topic != null ? null : map.selected();
        Place place = map == null || topic == null ? null : map.chosen();
        View bar = findViewById(R.id.bar);
        bar.setClickable(country != null);
        findViewById(R.id.open).setVisibility(country == null ? View.GONE : View.VISIBLE);
        ImageView picture = findViewById(R.id.city);
        boolean city = place != null && place.subject == Subject.CITY;
        picture.setImageDrawable(city ? CountryPage.large(this, pictures, place) : null);
        picture.setVisibility(city ? View.VISIBLE : View.GONE);
        if (country != null) {
            fillBar(country);
        } else if (place != null) {
            fill(bar, null, place.name(),
                    String.join("\n", CountryPage.where(this, place), place.about).strip(), false);
        }
        layers.setVisibility(searching ? View.INVISIBLE : View.VISIBLE);
        if (searching) {
            sheet.animate().cancel();
            sheet.setVisibility(View.INVISIBLE);
        } else if (pages.isEmpty()) {
            slide(country != null || place != null ? Rest.BAR : Rest.HIDDEN);
        }
    }

    private void fillBar(Country country) {
        fill(findViewById(R.id.bar), flag(country), country.name(), country.capital(), studied.contains(country));
    }

    void push(Country country) {
        CountryPage page = open(country);
        if (pages.size() == 1) {
            whenLaidOut(page.view, () -> slide(Rest.PAGE));
            return;
        }
        View below = pages.get(pages.size() - 2).view;
        page.view.setTranslationY(sheet.getHeight());
        page.view.animate()
                .translationY(0)
                .setDuration(SLIDE)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> below.setVisibility(View.INVISIBLE));
    }

    private CountryPage open(Country country) {
        CountryPage page = new CountryPage(this, pictures, country);
        page.view.setAlpha(pages.isEmpty() && !visiting ? 0 : 1);
        ((ViewGroup) findViewById(R.id.pages)).addView(page.view);
        pages.add(page);
        showCountry(country);
        listenForBack();
        return page;
    }

    private void pop() {
        CountryPage top = pages.remove(pages.size() - 1);
        CountryPage below = top();
        below.view.setVisibility(View.VISIBLE);
        showCountry(below.country);
        listenForBack();
        top.view.animate()
                .translationY(top.view.getHeight())
                .setDuration(SLIDE)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> ((ViewGroup) findViewById(R.id.pages)).removeView(top.view));
    }

    private CountryPage top() {
        return pages.isEmpty() ? null : pages.get(pages.size() - 1);
    }

    private void showCountry(Country country) {
        if (map.selected() != country) {
            map.choose(country);
        }
        fillBar(country);
    }

    void studiedChanged() {
        studied = CountryPage.studied(this);
        if (topic == null) {
            map.fill(studied);
        }
        results.notifyDataSetChanged();
        fillBar(top().country);
    }

    private float y(Rest place) {
        return switch (place) {
            case HIDDEN -> sheet.getHeight();
            case BAR -> sheet.getHeight() - barHeight();
            case PAGE -> 0;
        };
    }

    private int barHeight() {
        View bar = findViewById(R.id.bar);
        bar.measure(View.MeasureSpec.makeMeasureSpec(sheet.getWidth(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.UNSPECIFIED);
        return bar.getMeasuredHeight();
    }

    private void slide(Rest to) {
        sheet.animate().cancel();
        if (to != Rest.HIDDEN && sheet.getVisibility() != View.VISIBLE) {
            place(y(Rest.HIDDEN));
            sheet.setVisibility(View.VISIBLE);
        }
        sheet.animate()
                .translationY(y(to))
                .setDuration(SLIDE)
                .setInterpolator(new DecelerateInterpolator())
                .setUpdateListener(step -> place(sheet.getTranslationY()))
                .withEndAction(() -> settle(to));
    }

    private void settle(Rest at) {
        rest = at;
        if (visiting && at == Rest.HIDDEN) {
            finish();
            return;
        }
        if (at != Rest.PAGE && !pages.isEmpty()) {
            ((ViewGroup) findViewById(R.id.pages)).removeAllViews();
            pages.clear();
            listenForBack();
        }
        place(y(at));
        if (at == Rest.HIDDEN) {
            sheet.setVisibility(View.INVISIBLE);
        }
    }

    private void place(float y) {
        sheet.setTranslationY(y);
        int bar = findViewById(R.id.bar).getMeasuredHeight();
        layers.setTranslationY(-Math.min(bar, sheet.getHeight() - y));
        float peek = sheet.getHeight() - bar;
        morph(pages.isEmpty() || peek <= 0 ? 0 : Math.max(0, Math.min(1, 1 - y / peek)));
    }

    private void morph(float open) {
        Arrays.fill(corners, 0, 4, (1 - open) * round);
        shape.setCornerRadii(corners);
        if (visiting) {
            return;
        }
        View bar = findViewById(R.id.bar);
        bar.setAlpha(Math.max(0, 1 - 2 * open));
        CountryPage page = top();
        if (page != null) {
            page.view.setAlpha(Math.max(0, 2 * open - 1));
        }
        fly(page != null && page.view.isLaidOut() && open > 0 && open < 1 ? page : null);
        if (!flying) {
            return;
        }
        float grow = open * open;
        float aside = Math.min(1, 3 * open);
        float down = Math.max(0, Math.min(1, 3 * open - 1));
        TextView barName = bar.findViewById(R.id.title);
        RectF from = drawn(bar.findViewById(R.id.picture));
        RectF to = drawn(page.flag);
        to.offset(0, page.view.getScrollY());
        float scale = lerp(from.width(), to.width(), grow) / flyingFlag.getWidth();
        flyingFlag.setScaleX(scale);
        flyingFlag.setScaleY(scale);
        flyingFlag.setTranslationX(lerp(from.left, to.left, grow));
        flyingFlag.setTranslationY(lerp(from.top, to.top, grow));
        PointF start = textStart(barName);
        PointF end = textStart(page.name);
        end.offset(0, page.view.getScrollY());
        float size = lerp(barName.getTextSize(), page.name.getTextSize(), grow) / flyingName.getTextSize();
        flyingName.setScaleX(size);
        flyingName.setScaleY(size);
        flyingName.setTranslationX(lerp(start.x, end.x, aside));
        flyingName.setTranslationY(lerp(start.y, end.y, down));
    }

    private void fly(CountryPage page) {
        if ((page != null) == flying) {
            return;
        }
        flying = page != null;
        View bar = findViewById(R.id.bar);
        float real = flying ? 0 : 1;
        bar.findViewById(R.id.picture).setAlpha(real);
        bar.findViewById(R.id.title).setAlpha(real);
        CountryPage top = top();
        if (top != null) {
            top.flag.setAlpha(real);
            top.name.setAlpha(real);
        }
        if (!flying) {
            sheet.getOverlay().clear();
            return;
        }
        RectF flag = drawn(page.flag);
        flyingFlag.setImageDrawable(page.flag.getDrawable());
        lay(flyingFlag, View.MeasureSpec.makeMeasureSpec(Math.round(flag.width()), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(Math.round(flag.height()), View.MeasureSpec.EXACTLY));
        flyingName.setTypeface(page.name.getTypeface());
        flyingName.setTextColor(page.name.getTextColors());
        flyingName.setTextSize(TypedValue.COMPLEX_UNIT_PX, page.name.getTextSize());
        flyingName.setText(page.name.getText());
        lay(flyingName, View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        sheet.getOverlay().add(flyingFlag);
        sheet.getOverlay().add(flyingName);
    }

    private static void lay(View view, int width, int height) {
        view.measure(width, height);
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
    }

    private RectF drawn(ImageView image) {
        RectF rect = new RectF(image.getDrawable().getBounds());
        image.getImageMatrix().mapRect(rect);
        rect.offset(image.getPaddingLeft(), image.getPaddingTop());
        return inSheet(rect, image);
    }

    private PointF textStart(TextView text) {
        Layout layout = text.getLayout();
        RectF start = new RectF();
        start.offset(text.getTotalPaddingLeft() + (layout == null ? 0 : layout.getLineLeft(0)),
                text.getTotalPaddingTop());
        inSheet(start, text);
        return new PointF(start.left, start.top);
    }

    private RectF inSheet(RectF rect, View view) {
        Rect offset = new Rect();
        sheet.offsetDescendantRectToMyCoords(view, offset);
        rect.offset(offset.left, offset.top);
        return rect;
    }

    private static float lerp(float from, float to, float share) {
        return from + (to - from) * share;
    }

    private boolean drag(View view, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            sheet.animate().cancel();
            dragging = false;
            downY = event.getRawY();
            dragStart = downY - sheet.getTranslationY();
            speed = VelocityTracker.obtain();
        }
        if (speed == null) {
            return false;
        }
        MotionEvent raw = MotionEvent.obtain(event);
        raw.setLocation(event.getRawX(), event.getRawY());
        speed.addMovement(raw);
        raw.recycle();
        if (action == MotionEvent.ACTION_MOVE && !dragging && Math.abs(event.getRawY() - downY) > slop) {
            dragging = true;
            if (view.isClickable()) {
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                view.onTouchEvent(cancel);
                cancel.recycle();
            }
            if (event.getRawY() < downY && pages.isEmpty() && topic == null && map.selected() != null) {
                open(map.selected());
            }
        }
        if (action == MotionEvent.ACTION_MOVE && dragging) {
            float highest = pages.isEmpty() ? y(Rest.BAR) : 0;
            place(Math.max(highest, Math.min(sheet.getHeight(), event.getRawY() - dragStart)));
        }
        boolean handled = dragging || !view.isClickable();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            speed.computeCurrentVelocity(1000);
            float velocity = speed.getYVelocity() / getResources().getDisplayMetrics().density;
            speed.recycle();
            speed = null;
            if (dragging) {
                dragging = false;
                letGo(velocity);
            }
        }
        return handled;
    }

    private void letGo(float velocity) {
        List<Rest> stops = visiting ? List.of(Rest.PAGE, Rest.HIDDEN)
                : pages.isEmpty() ? List.of(Rest.BAR, Rest.HIDDEN) : List.of(Rest.PAGE, Rest.BAR, Rest.HIDDEN);
        float y = sheet.getTranslationY();
        Rest to = stops.contains(rest) ? rest : Rest.BAR;
        if (velocity > FLICK) {
            to = stops.stream().filter(stop -> y(stop) > y).findFirst().orElse(Rest.HIDDEN);
        } else if (velocity < -FLICK) {
            to = stops.stream().filter(stop -> y(stop) < y).reduce((first, second) -> second).orElse(stops.get(0));
        } else if (y > y(to)) {
            for (Rest stop : stops) {
                if (y(stop) > y(to) && y > y(to) + (y(stop) - y(to)) / 4) {
                    to = stop;
                }
            }
        } else {
            for (int i = stops.size() - 1; i >= 0; i--) {
                Rest stop = stops.get(i);
                if (y(stop) < y(to) && y < y(to) - (y(to) - y(stop)) / 4) {
                    to = stop;
                }
            }
        }
        if (to == Rest.HIDDEN) {
            map.unselect();
        }
        slide(to);
    }

    private static void whenLaidOut(View view, Runnable then) {
        view.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                view.getViewTreeObserver().removeOnPreDrawListener(this);
                then.run();
                return true;
            }
        });
    }

    private Drawable flag(Country country) {
        return flags.computeIfAbsent(country, pictures::flag);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    static void fill(View row, Drawable picture, String title, String line, boolean checked) {
        row.findViewById(R.id.check).setVisibility(checked ? View.VISIBLE : View.GONE);
        ImageView image = row.findViewById(R.id.picture);
        image.setImageDrawable(picture);
        image.setVisibility(picture == null ? View.GONE : View.VISIBLE);
        TextView first = row.findViewById(R.id.title);
        first.setText(title);
        TextView second = row.findViewById(R.id.line);
        second.setText(line);
        second.setVisibility(line.isEmpty() ? View.GONE : View.VISIBLE);
    }

    static void shorten(View row) {
        TextView line = row.findViewById(R.id.line);
        line.setMaxLines(2);
        line.setEllipsize(TextUtils.TruncateAt.END);
    }

    private static boolean matches(Language language, Item item, String typed, String simple) {
        if (matches(language, item.names, typed, simple)) {
            return true;
        }
        if (item instanceof Country country) {
            return matches(language, country.capitals, typed, simple);
        }
        return typed.length() >= 3 && ((Place) item).countries.stream()
                .anyMatch(each -> matches(language, each.names, typed, simple));
    }

    private static boolean matches(Language language, List<Name> names, String typed, String simple) {
        for (Name name : names) {
            if (name.plain().startsWith(simple) || Language.plain(name.text()).startsWith(typed)) {
                return true;
            }
            for (String word : name.text().split("[\\s'’-]+")) {
                if (language.simplify(word).startsWith(simple) && (typed.length() >= 3 || language.counts(word))) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean closable() {
        return !pages.isEmpty() || searching || choosing || topic != null;
    }

    static void pullDown(View handle, View sheet, Consumer<Boolean> letGo) {
        handle.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> view.setTag(event.getRawY() - sheet.getTranslationY());
                case MotionEvent.ACTION_MOVE ->
                        sheet.setTranslationY(Math.max(0, event.getRawY() - (float) view.getTag()));
                case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        letGo.accept(sheet.getTranslationY() > sheet.getHeight() / 4f);
            }
            return true;
        });
    }

    private void listenForBack() {
        boolean open = closable();
        if (Build.VERSION.SDK_INT < 33 || open == (closer != null)) {
            return;
        }
        OnBackInvokedDispatcher dispatcher = getOnBackInvokedDispatcher();
        if (open) {
            OnBackInvokedCallback callback = this::closeTop;
            dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
            closer = callback;
        } else {
            dispatcher.unregisterOnBackInvokedCallback((OnBackInvokedCallback) closer);
            closer = null;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (closable()) {
            closeTop();
        } else {
            super.onBackPressed();
        }
    }

    private void closeTop() {
        CountryPage top = top();
        if (top != null && top.shrink()) {
            return;
        }
        if (pages.size() > 1) {
            pop();
        } else if (searching) {
            closeSearch();
        } else if (choosing) {
            showPanel(false);
        } else if (top != null) {
            slide(visiting ? Rest.HIDDEN : Rest.BAR);
        } else {
            showTopic(null);
        }
    }

    private final class Results extends BaseAdapter {
        private final List<Object> items = new ArrayList<>();

        void filter(String text) {
            Language language = World.get(StudyActivity.this).language;
            String typed = Language.plain(text.strip());
            String simple = language.simplify(typed);
            items.clear();
            String letter = "";
            for (Item item : topic == null ? countries : places) {
                if (matches(language, item, typed, simple)) {
                    String first = Language.initial(item.name());
                    if (!first.equals(letter)) {
                        items.add(first);
                        letter = first;
                    }
                    items.add(item);
                }
            }
            notifyDataSetChanged();
        }

        Optional<Object> first() {
            return items.stream().filter(Item.class::isInstance).findFirst();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Object getItem(int position) {
            return items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            return items.get(position) instanceof String ? 0 : 1;
        }

        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int position) {
            return getItemViewType(position) == 1;
        }

        @Override
        public View getView(int position, View view, ViewGroup parent) {
            Object item = items.get(position);
            if (item instanceof String letter) {
                TextView heading = view != null ? (TextView) view
                        : (TextView) getLayoutInflater().inflate(R.layout.heading, parent, false);
                heading.setText(letter);
                return heading;
            }
            View row = view;
            if (row == null) {
                row = getLayoutInflater().inflate(R.layout.row, parent, false);
                shorten(row);
            }
            if (item instanceof Country country) {
                fill(row, flag(country), country.name(), country.capital(), studied.contains(country));
            } else {
                Place place = (Place) item;
                fill(row, null, place.name(), CountryPage.where(StudyActivity.this, place), false);
            }
            return row;
        }
    }
}
