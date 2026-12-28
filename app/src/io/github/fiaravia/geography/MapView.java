package io.github.fiaravia.geography;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.PictureDrawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.OverScroller;

import io.github.fiaravia.geography.Question.Subject;
import io.github.fiaravia.geography.World.Continent;
import io.github.fiaravia.geography.World.Country;
import io.github.fiaravia.geography.World.Line;
import io.github.fiaravia.geography.World.Place;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

public final class MapView extends View {

    private static final float CLOSEST_PLACE = 60;
    private static final float CLOSEST_ANSWER = 20;
    private static final float SMALLEST = 0.01f;
    private static final float DOUBLE_TAP = 3;
    private static final int GLIDE = 400;
    private static final int SPREAD = 800;
    private static final int RESTING = 50;
    private static final float SLIDE = 70;
    private static final float SURROUNDINGS = 25;
    private static final double KILOMETERS = 111.2;
    private static final float SMALLEST_FOCUS = 3;
    private static final float FILLED = 0.85f;
    private static final float MARKING = 6;
    private static final float DOT = 3;
    private static final float CAPITAL_DOT = 4;
    private static final float CITY_DOT = 2.5f;
    private static final float HIDDEN = 3;
    private static final float[] GAPS = {0.9f, 0.36f, 0.14f, 0.06f, 0.02f, 0};
    private static final int COARSE = 2;

    private static final class Area {
        final Country country;
        final float x;
        final float y;
        final float size;
        final RectF bounds = new RectF();
        float room = Float.MAX_VALUE;
        final RectF focus = new RectF();

        private final List<float[]> rings = new ArrayList<>();
        private final List<float[]> borders = new ArrayList<>();
        private final Path[] land = new Path[GAPS.length];
        private final Path[] edges = new Path[GAPS.length];

        Area(Country country, Line[][] main, Line[][] islands) {
            this.country = country;
            x = country == null ? 0 : country.labelLongitude;
            y = country == null ? 0 : project(country.labelLatitude);
            add(main);
            RectF largest = boundsOf(rings.get(0));
            size = Math.max(largest.width(), largest.height());
            focus.set(bounds);
            if (country != null && !country.clearShape) {
                focus.set(x, y, x, y);
                focus.inset(-Math.min(bounds.width(), SURROUNDINGS) / 2, -Math.min(bounds.height(), SURROUNDINGS) / 2);
            }
            add(islands);
        }

        private void add(Line[][] lines) {
            for (Line[] ring : lines) {
                float[] points = project(Line.join(ring));
                rings.add(points);
                bounds.union(boundsOf(points));
                for (Line line : ring) {
                    if (!line.coast() && !line.reversed()) {
                        borders.add(project(line.points()));
                    }
                }
            }
        }

        Path land(int level) {
            if (land[level] == null) {
                land[level] = trace(rings, GAPS[level]);
            }
            return land[level];
        }

        Path borders(int level) {
            if (edges[level] == null) {
                edges[level] = trace(borders, GAPS[level]);
            }
            return edges[level];
        }

        private static Path trace(List<float[]> lines, float gap) {
            Path path = new Path();
            path.setFillType(Path.FillType.EVEN_ODD);
            for (float[] points : lines) {
                int last = points.length - 2;
                float x = points[0];
                float y = points[1];
                path.moveTo(x, y);
                if (last == 0) {
                    path.lineTo(x, y);
                }
                for (int i = 2; i <= last; i += 2) {
                    if (i == last || Math.abs(points[i] - x) + Math.abs(points[i + 1] - y) > gap) {
                        x = points[i];
                        y = points[i + 1];
                        path.lineTo(x, y);
                    }
                }
            }
            return path;
        }

        float distance(float x, float y) {
            boolean inside = false;
            double nearest = Double.MAX_VALUE;
            for (float[] ring : rings) {
                int j = ring.length - 2;
                for (int i = 0; i < ring.length; i += 2) {
                    float ax = ring[i] - x;
                    float ay = ring[i + 1] - y;
                    float bx = ring[j] - x;
                    float by = ring[j + 1] - y;
                    if (ay > 0 != by > 0 && ax + (bx - ax) * ay / (ay - by) > 0) {
                        inside = !inside;
                    }
                    nearest = Math.min(nearest, Math.hypot(ax, ay));
                    j = i;
                }
            }
            return inside ? 0 : (float) nearest;
        }

        private static RectF boundsOf(float[] points) {
            RectF result = new RectF(points[0], points[1], points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) {
                result.union(points[i], points[i + 1]);
            }
            return result;
        }

        private static float[] project(float[] points) {
            float[] result = new float[points.length];
            for (int i = 0; i < points.length; i += 2) {
                result[i] = points[i];
                result[i + 1] = project(points[i + 1]);
            }
            return result;
        }

        private static float project(float latitude) {
            return (float) -Math.toDegrees(Math.log(Math.tan(Math.toRadians(45 + latitude / 2))));
        }

        private static float latitude(float y) {
            return (float) Math.toDegrees(2 * Math.atan(Math.exp(Math.toRadians(-y)))) - 90;
        }
    }

    private static List<Area> areas;
    private static List<Path> heights;
    private static World drawn;

    private final RectF world = new RectF();
    private final RectF visible = new RectF();
    private final Paint land = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint marker = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int landColor;
    private final int territoryColor;
    private final int markerColor;
    private final int accentColor;
    private final int heightColor;
    static final float PALE = 0.4f;
    private final int paleColor;
    private final int[] shades = new int[3];
    private final float dp = getResources().getDisplayMetrics().density;
    private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();

    private final GestureDetector touches = new GestureDetector(getContext(), new Touches());
    private final OverScroller fling = new OverScroller(getContext());
    private ValueAnimator glide = new ValueAnimator();
    private float span;
    private long spanTime;
    private double growth;
    private final RenderNode sheet = new RenderNode("land");
    private boolean outdated = true;
    private float sheetScale;
    private float sheetLeft;
    private float sheetTop;
    private final RenderNode plain = new RenderNode("plain");
    private final Path reached = new Path();
    private boolean spreading;
    private ValueAnimator spread = new ValueAnimator();
    private Map<Country, Integer> filled = Map.of();
    private Map<Country, Integer> before = Map.of();
    private final Runnable release = sheet::discardDisplayList;
    private boolean moved;
    private boolean moving;
    private final Runnable rest = () -> {
        moving = false;
        invalidate();
    };

    private boolean near;
    private boolean collecting;
    private Continent continent;

    private Country selected;
    private boolean answering;
    private boolean pinning;
    private boolean browsing;
    private List<Place> topic = List.of();
    private final List<Path> topicOutlines = new ArrayList<>();
    private final List<RectF> topicBounds = new ArrayList<>();
    private int[] topicShades;
    private final Map<Place, List<Path>> topicLayers = new HashMap<>();
    private Place chosen;
    private Place place;
    private List<float[]> lines = List.of();
    private final Path outline = new Path();
    private final List<Path> layers = new ArrayList<>();
    private float[] pin;
    private float[] way;
    private final RectF extent = new RectF();
    private final RectF focus = new RectF();
    private float whole;
    private float closest;
    private float scale;
    private float left;
    private float top;

    public MapView(Context context, AttributeSet attributes) {
        super(context, attributes);
        TypedArray colors = context.obtainStyledAttributes(new int[]{
                android.R.attr.colorBackground, android.R.attr.textColorSecondary,
                android.R.attr.colorButtonNormal, android.R.attr.colorAccent, android.R.attr.textColorPrimary});
        border.setColor(colors.getColor(0, 0));
        markerColor = colors.getColor(1, 0);
        landColor = colors.getColor(2, 0);
        accentColor = colors.getColor(3, 0);
        heightColor = (int) new ArgbEvaluator().evaluate(0.2f, accentColor, colors.getColor(4, 0));
        territoryColor = (int) new ArgbEvaluator().evaluate(0.3f, border.getColor(), landColor);
        paleColor = (int) new ArgbEvaluator().evaluate(PALE, landColor, accentColor);
        for (int i = 0; i < shades.length; i++) {
            shades[i] = (int) new ArgbEvaluator().evaluate(i / 4f, accentColor, border.getColor());
        }
        colors.recycle();
        land.setStrokeJoin(Paint.Join.ROUND);
        land.setStrokeCap(Paint.Cap.ROUND);
        border.setStyle(Paint.Style.STROKE);
        marker.setStyle(Paint.Style.STROKE);
        sheet.setUseCompositingLayer(true, null);
        plain.setUseCompositingLayer(true, null);
        touches.setIsLongpressEnabled(false);
        prepare(context);
        for (Area area : areas) {
            world.union(area.bounds);
        }
    }

    static synchronized void prepare(Context context) {
        World world = World.get(context);
        if (drawn != world) {
            drawn = world;
            heights = curves(world.layers);
            areas = createAreas(world);
        }
    }

    static Path land(Continent continent) {
        Path path = new Path();
        areas.stream().filter(area -> area.country != null && area.country.continents.get(0) == continent)
                .forEach(area -> path.addPath(area.land(COARSE)));
        return path;
    }

    static RectF box(Continent continent) {
        return new RectF(continent.west, Area.project(continent.north), continent.east, Area.project(continent.south));
    }

    private static List<Path> curves(float[][][] layers) {
        List<Path> result = new ArrayList<>();
        for (float[][] layer : layers) {
            Path path = new Path();
            path.setFillType(Path.FillType.EVEN_ODD);
            for (float[] line : layer) {
                float[] points = Area.project(line);
                int last = points.length - 2;
                path.moveTo((points[0] + points[last - 2]) / 2, (points[1] + points[last - 1]) / 2);
                for (int i = 0; i < last; i += 2) {
                    path.quadTo(points[i], points[i + 1], (points[i] + points[i + 2]) / 2,
                            (points[i + 1] + points[i + 3]) / 2);
                }
            }
            result.add(path);
        }
        return result;
    }

    private static List<Area> createAreas(World world) {
        List<Area> result = new ArrayList<>();
        result.add(new Area(null, world.territories, new Line[0][]));
        for (Country country : world.countries) {
            result.add(new Area(country, country.rings, country.islands));
        }
        for (Area area : result) {
            for (Area other : result) {
                if (other != area && other.country != null) {
                    area.room = Math.min(area.room, (float) Math.hypot(area.x - other.x, area.y - other.y));
                }
            }
        }
        return result;
    }

    void ask(boolean spot) {
        clear();
        answering = !spot;
        pinning = spot;
        frame();
    }

    void select(Country country) {
        ask(false);
        selected = country;
    }

    void browse(Set<Country> countries) {
        ask(false);
        browsing = true;
        fill(countries);
    }

    void browse(List<Place> places) {
        clear();
        browsing = true;
        Map<Place, RectF> boxes = places.stream().collect(Collectors.toMap(each -> each, MapView::box));
        topic = places.stream()
                .sorted(Comparator.comparing(each -> -Math.max(boxes.get(each).width(), boxes.get(each).height())))
                .collect(Collectors.toList());
        topicShades = new int[topic.size()];
        for (Place each : topic) {
            Path outline = new Path();
            for (float[] line : each.lines()) {
                outline.addPath(Area.trace(List.of(Area.project(line)), 0));
            }
            topicOutlines.add(outline);
            topicBounds.add(boxes.get(each));
            if (each.subject == Subject.MOUNTAINS) {
                topicLayers.put(each, curves(each.layers));
            } else if (each.subject == Subject.SEA) {
                int last = topicBounds.size() - 1;
                topicShades[last] = freeShade(last);
            }
        }
        frame();
    }

    private static RectF box(Place place) {
        RectF box = Area.boundsOf(Area.project(place.lines()[0]));
        for (float[] line : place.lines()) {
            RectF bounds = Area.boundsOf(Area.project(line));
            if (Math.abs(bounds.centerX() - box.centerX()) < 180) {
                box.union(bounds);
            }
        }
        return box;
    }

    private int freeShade(int index) {
        boolean[] taken = new boolean[shades.length];
        for (int i = 0; i < index; i++) {
            if (topic.get(i).subject == Subject.SEA && RectF.intersects(topicBounds.get(i), topicBounds.get(index))) {
                Path common = new Path();
                common.op(topicOutlines.get(i), topicOutlines.get(index), Path.Op.INTERSECT);
                taken[topicShades[i]] |= !common.isEmpty();
            }
        }
        int shade = 0;
        while (shade < shades.length - 1 && taken[shade]) {
            shade++;
        }
        return shade;
    }

    void choose(Place place) {
        chosen = place;
        focus.set(topicBounds.get(topic.indexOf(place)));
        focus.inset(Math.min(0, focus.width() - SMALLEST_FOCUS) / 2, Math.min(0, focus.height() - SMALLEST_FOCUS) / 2);
        frame();
    }

    Place chosen() {
        return chosen;
    }

    void unselect() {
        selected = null;
        chosen = null;
        outdated = true;
        invalidate();
    }

    void collect(Continent where) {
        clear();
        collecting = true;
        continent = where;
        if (continent != null) {
            focus.set(box(continent));
        }
        frame();
    }

    Animator collect(List<Country> countries, List<Country> found) {
        Map<Country, Integer> last = filled;
        filled = colors(countries, found);
        return spread(last);
    }

    void fill(Set<Country> countries) {
        filled = colors(countries, countries);
        outdated = true;
        invalidate();
    }

    private Map<Country, Integer> colors(Collection<Country> countries, Collection<Country> found) {
        return countries.stream().collect(Collectors.toMap(country -> country,
                country -> found.contains(country) ? accentColor : paleColor));
    }

    Map<Country, Integer> badges(ToIntFunction<Badge.Level> color) {
        Map<Country, Integer> colors = new HashMap<>();
        for (Country country : World.get(getContext()).countries) {
            Badge.Level level = Badge.of(getContext(), country).level();
            if (level != Badge.Level.NONE) {
                colors.put(country, color.applyAsInt(level));
            }
        }
        return colors;
    }

    void choose(Country country) {
        selected = country;
        for (Area each : areas) {
            if (each.country == country) {
                focus.set(each.focus);
            }
        }
        frame();
    }

    void show(Map<Country, Integer> colors) {
        clear();
        filled = colors;
        frame();
    }

    void show(List<Country> countries, List<Country> found) {
        show(colors(countries, found));
        areas.stream().filter(area -> filled.containsKey(area.country)).forEach(area -> extent.union(area.focus));
        focus.set(extent);
        frame();
    }

    void show(Country country) {
        clear();
        selected = country;
        for (Area each : areas) {
            if (each.country == country) {
                extent.set(each.focus);
                lines = each.rings;
            }
        }
        focus.set(extent);
        frame();
    }

    void show(Place shown) {
        show(shown, SMALLEST_FOCUS);
    }

    void visit(Place shown) {
        show(shown, switch (shown.subject) {
            case ISLAND -> shown.surroundings;
            case SEA -> 0;
            default -> SMALLEST_FOCUS;
        });
    }

    private void show(Place shown, float smallest) {
        if (shown.subject == Subject.CITY) {
            show(shown.countries.get(0));
            place = shown;
            return;
        }
        clear();
        place = shown;
        lines = Arrays.stream(shown.lines()).map(Area::project).collect(Collectors.toList());
        lines.forEach(line -> outline.addPath(Area.trace(List.of(line), 0)));
        extent.set(box(shown));
        if (shown.subject == Subject.MOUNTAINS) {
            layers.addAll(curves(shown.layers));
        }
        focus.set(extent);
        focus.inset(Math.min(0, focus.width() - smallest) / 2, Math.min(0, focus.height() - smallest) / 2);
        frame();
    }

    void approach(Place shown) {
        show(shown);
        near = true;
        frame();
    }

    void mark(float[] spot) {
        pin = spot;
        focus.union(spot[0], Area.project(spot[1]));
        frame();
    }

    void trace(Place start, float degrees) {
        float[] point = start.lines()[0];
        way = new float[]{point[0], Area.project(point[1]), degrees};
        focus.union(point[0], way[1]);
        if (point[0] + degrees < world.left || point[0] + degrees > world.right) {
            focus.setEmpty();
        }
        frame();
    }

    private static final class Source {
        final float x;
        final float y;
        final List<float[]> lines;
        double farthest;

        Source(Place city, RectF middle, List<float[]> lines) {
            x = city == null ? middle.centerX() : city.lines()[0][0];
            y = city == null ? middle.centerY() : Area.project(city.lines()[0][1]);
            this.lines = lines;
        }

        void measure(RectF visible) {
            for (float[] line : lines) {
                for (int i = 0; i < line.length; i += 2) {
                    if (visible.contains(line[i], line[i + 1])) {
                        farthest = Math.max(farthest, Math.hypot(line[i] - x, line[i + 1] - y));
                    }
                }
            }
        }
    }

    Animator spread() {
        if (!filled.isEmpty()) {
            return spread(Map.of());
        }
        Place city = place == null ? selected.seat : place.subject == Subject.CITY ? place : null;
        return spread(List.of(new Source(city, extent, lines)));
    }

    Animator spread(Map<Country, Integer> colors) {
        before = colors;
        return spread(areas.stream()
                .filter(area -> filled.containsKey(area.country)
                        && !filled.get(area.country).equals(before.get(area.country)))
                .map(area -> new Source(area.country.seat, area.focus, area.rings))
                .collect(Collectors.toList()));
    }

    private Animator spread(List<Source> sources) {
        spread.cancel();
        spreading = true;
        reached.rewind();
        outdated = true;
        invalidate();
        ValueAnimator effect = ValueAnimator.ofFloat(0, 1).setDuration(SPREAD);
        effect.setInterpolator(new DecelerateInterpolator());
        effect.addUpdateListener(step -> {
            reached.rewind();
            for (Source source : sources) {
                float radius = (float) (source.farthest * (float) step.getAnimatedValue() * scale);
                reached.addCircle(left + source.x * scale, top + source.y * scale, radius, Path.Direction.CW);
            }
            invalidate();
        });
        effect.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationStart(Animator animation) {
                sources.forEach(source -> source.measure(visible));
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                spreading = false;
                plain.discardDisplayList();
                invalidate();
            }
        });
        spread = effect;
        return effect;
    }

    private void clear() {
        spreading = false;
        filled = Map.of();
        before = Map.of();
        collecting = false;
        continent = null;
        selected = null;
        answering = false;
        pinning = false;
        browsing = false;
        topic = List.of();
        topicOutlines.clear();
        topicBounds.clear();
        topicLayers.clear();
        chosen = null;
        place = null;
        near = false;
        lines = List.of();
        outline.rewind();
        layers.clear();
        pin = null;
        way = null;
        extent.setEmpty();
        focus.setEmpty();
    }

    Country selected() {
        return selected;
    }

    float[] pin() {
        return pin;
    }

    private void frame() {
        stop();
        measure();
        moved = false;
        scale = whole;
        if (!focus.isEmpty()) {
            float fitting = continent != null ? Math.min(getWidth() / focus.width(), getHeight() / focus.height())
                    : 0.4f * Math.min(getWidth(), getHeight()) / Math.max(focus.width(), focus.height());
            float most = selected != null ? whole * CLOSEST_ANSWER
                    : extent.isEmpty() ? whole * CLOSEST_PLACE : Math.max(whole * CLOSEST_PLACE, fill());
            scale = near ? FILLED * fill() : Math.max(whole, Math.min(most, fitting));
            left = getWidth() / 2f - focus.centerX() * scale;
            top = getHeight() / 2f - focus.centerY() * scale;
        }
        limit();
    }

    private void measure() {
        outdated = true;
        whole = Math.min(getWidth() / world.width(), getHeight() / world.height());
        closest = Math.min(getWidth(), getHeight()) / SMALLEST;
    }

    private float fill() {
        return Math.min(getWidth() / Math.max(SMALLEST, extent.width()),
                getHeight() / Math.max(SMALLEST, extent.height()));
    }

    private void limit() {
        left = limit(left, world.left, world.right, getWidth());
        top = limit(top, world.top, world.bottom, getHeight());
        invalidate();
    }

    private void move() {
        limit();
        moved = true;
        moving = true;
        removeCallbacks(rest);
        postDelayed(rest, 100);
    }

    private float limit(float offset, float start, float end, int size) {
        float margin = (size - (end - start) * whole) / 2;
        return Math.max(size - margin - end * scale, Math.min(margin - start * scale, offset));
    }

    private void zoom(float target, float x, float y) {
        float next = Math.max(whole, Math.min(closest, target));
        left = x - (x - left) * next / scale;
        top = y - (y - top) * next / scale;
        scale = next;
        move();
    }

    private void glide(double factor, float x, float y) {
        float start = scale;
        glide = ValueAnimator.ofFloat(0, 1).setDuration(GLIDE);
        glide.setInterpolator(new DecelerateInterpolator());
        glide.addUpdateListener(step ->
                zoom((float) (start * Math.pow(factor, (float) step.getAnimatedValue())), x, y));
        glide.start();
    }

    private void stop() {
        fling.forceFinished(true);
        glide.cancel();
    }

    private float markerRadius() {
        return 8 * dp * (float) Math.min(1, Math.sqrt(scale / whole / MARKING));
    }

    private boolean isMarked(Area area) {
        float diameter = 2 * markerRadius();
        if (area.country == null || area.size * scale > diameter) {
            return false;
        }
        if (area.country == selected) {
            return true;
        }
        if (collecting) {
            return filled.containsKey(area.country) && area.size * scale < HIDDEN * dp;
        }
        boolean lonely = area.country.neighbors.isEmpty() && area.room * scale > diameter;
        return answering && (lonely || scale >= whole * MARKING);
    }

    private Place nearest(float touchX, float touchY) {
        float longitude = (touchX - left) / scale;
        float latitude = Area.latitude((touchY - top) / scale);
        double reach = 24 * dp / scale * KILOMETERS * Math.cos(Math.toRadians(latitude));
        Place result = null;
        for (Place each : topic) {
            double distance = each.distance(longitude, latitude);
            if (distance <= reach) {
                reach = distance;
                result = each;
            }
        }
        return result;
    }

    private Country find(float touchX, float touchY) {
        float x = (touchX - left) / scale;
        float y = (touchY - top) / scale;
        float reach = 24 * dp / scale;
        float nearest = reach;
        Country result = null;
        for (Area area : areas) {
            if (area.country == null) {
                continue;
            }
            float distance = reach;
            if (isMarked(area)) {
                distance = (float) Math.hypot(area.x - x, area.y - y);
                if (distance * scale < markerRadius() && scale >= whole * MARKING) {
                    distance -= reach;
                }
            }
            if (distance >= 0 && x > area.bounds.left - reach && x < area.bounds.right + reach
                    && y > area.bounds.top - reach && y < area.bounds.bottom + reach) {
                distance = Math.min(distance, area.distance(x, y));
            }
            if (distance < nearest) {
                nearest = distance;
                result = area.country;
            }
        }
        return result;
    }

    Drawable picture(int width, int height) {
        layout(0, 0, width, height);
        Picture picture = new Picture();
        Canvas canvas = picture.beginRecording(width, height);
        canvas.clipRect(0, 0, width, height);
        drawLand(canvas, 0, 0, true);
        for (Area area : areas) {
            if (selected != null && area.country == selected && area.size * scale * 30 < width) {
                drawMarker(canvas, area);
            }
        }
        if (place != null && Math.max(extent.width(), extent.height()) * scale * 30 < width) {
            drawRing(canvas);
        }
        picture.endRecording();
        return new PictureDrawable(picture);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        if (moved) {
            left += (width - oldWidth) / 2f;
            top += (height - oldHeight) / 2f;
            measure();
            zoom(scale, width / 2f, height / 2f);
        } else {
            frame();
        }
    }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) {
            removeCallbacks(release);
            invalidate();
        } else {
            postDelayed(release, 1000);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.clipRect(0, 0, getWidth(), getHeight());
        if (canvas.isHardwareAccelerated()) {
            placeSheet();
            canvas.save();
            if (spreading) {
                canvas.clipOutPath(reached);
                canvas.drawRenderNode(plain);
                canvas.restore();
                canvas.save();
                canvas.clipPath(reached);
            }
            canvas.drawRenderNode(sheet);
            canvas.restore();
        } else {
            canvas.save();
            drawLand(canvas, 0, 0, true);
            canvas.restore();
        }
        for (Area area : areas) {
            if (isMarked(area)) {
                drawMarker(canvas, area);
            }
        }
        drawSigns(canvas);
    }

    private void drawMarker(Canvas canvas, Area area) {
        marker.setColor(area.country == selected ? accentColor
                : filled.containsKey(area.country) ? color(area.country, true) : markerColor);
        marker.setStrokeWidth(area.country == selected ? 3 * dp : collecting ? 2 * dp : dp);
        canvas.drawCircle(left + area.x * scale, top + area.y * scale, markerRadius(), marker);
    }

    private void drawSigns(Canvas canvas) {
        marker.setColor(markerColor);
        if (way != null) {
            marker.setStrokeWidth(2 * dp);
            marker.setPathEffect(new DashPathEffect(new float[]{6 * dp, 4 * dp}, 0));
            for (int turn = -360; turn <= 360; turn += 360) {
                float start = left + (way[0] + turn) * scale;
                float y = top + way[1] * scale;
                canvas.drawLine(start, y, start + way[2] * scale, y, marker);
            }
            marker.setPathEffect(null);
        }
        drawTopicSigns(canvas);
        Place city = place != null ? place : selected != null && !answering ? selected.seat : null;
        if (city != null && city.subject == Subject.CITY) {
            float[] point = city.lines()[0];
            drawDot(canvas, left + point[0] * scale, top + Area.project(point[1]) * scale, DOT, accentColor);
        } else if (place != null && isHidden()) {
            drawRing(canvas);
        }
        if (pin != null) {
            marker.setColor(pinning ? accentColor : markerColor);
            marker.setStrokeWidth(3 * dp);
            float x = left + pin[0] * scale;
            float y = top + Area.project(pin[1]) * scale;
            canvas.drawCircle(x, y, 8 * dp, marker);
            canvas.drawPoint(x, y, marker);
        }
    }

    private boolean isHidden() {
        return Math.max(extent.width(), extent.height()) * scale < 2 * markerRadius();
    }

    private void drawRing(Canvas canvas) {
        marker.setColor(accentColor);
        marker.setStrokeWidth(3 * dp);
        canvas.drawCircle(left + extent.centerX() * scale, top + extent.centerY() * scale, markerRadius(), marker);
    }

    private void drawDot(Canvas canvas, float x, float y, float radius, int color) {
        land.setStyle(Paint.Style.FILL);
        land.setColor(border.getColor());
        canvas.drawCircle(x, y, (radius + 2) * dp, land);
        land.setColor(color);
        canvas.drawCircle(x, y, radius * dp, land);
    }

    private void drawTopicSigns(Canvas canvas) {
        List<float[]> drawn = new ArrayList<>();
        for (int i = 0; i < topic.size(); i++) {
            if (topic.get(i) != chosen) {
                drawSign(canvas, topic.get(i), topicBounds.get(i), drawn);
            }
        }
        if (chosen != null) {
            drawSign(canvas, chosen, topicBounds.get(topic.indexOf(chosen)), new ArrayList<>());
        }
    }

    private void drawSign(Canvas canvas, Place each, RectF bounds, List<float[]> drawn) {
        float x = left + bounds.centerX() * scale;
        float y = top + bounds.centerY() * scale;
        boolean small = Math.max(bounds.width(), bounds.height()) * scale < 2 * markerRadius();
        if (each.subject != Subject.CITY && !small
                || drawn.stream().anyMatch(spot -> Math.hypot(spot[0] - x, spot[1] - y) < 12 * dp)) {
            return;
        }
        drawn.add(new float[]{x, y});
        int color = chosen == null || each == chosen ? accentColor : paleColor;
        if (each.subject == Subject.CITY) {
            drawDot(canvas, x, y, each.countries.get(0).seat == each ? CAPITAL_DOT : CITY_DOT, color);
        } else {
            marker.setColor(color);
            marker.setStrokeWidth(2 * dp);
            canvas.drawCircle(x, y, markerRadius(), marker);
        }
    }

    private void placeSheet() {
        int width = getWidth();
        int height = getHeight();
        int marginX = width / 4;
        int marginY = height / 4;
        float zoom = scale / sheetScale;
        float x = left - sheetLeft * zoom;
        float y = top - sheetTop * zoom;
        boolean covering = x <= marginX * zoom && x + (width + marginX) * zoom >= width
                && y <= marginY * zoom && y + (height + marginY) * zoom >= height;
        List<RenderNode> sheets = spreading ? List.of(sheet, plain) : List.of(sheet);
        boolean freed = !sheet.hasDisplayList() || spreading && !plain.hasDisplayList();
        if (outdated || freed || !covering || zoom > 2 || zoom != 1 && !moving) {
            for (RenderNode each : sheets) {
                each.setPosition(-marginX, -marginY, width + marginX, height + marginY);
                each.setPivotX(marginX);
                each.setPivotY(marginY);
                drawLand(each.beginRecording(), marginX, marginY, each == sheet);
                each.endRecording();
            }
            sheetScale = scale;
            sheetLeft = left;
            sheetTop = top;
            outdated = false;
            zoom = 1;
            x = 0;
            y = 0;
        }
        for (RenderNode each : sheets) {
            each.setScaleX(zoom);
            each.setScaleY(zoom);
            each.setTranslationX(Math.round(x));
            each.setTranslationY(Math.round(y));
        }
    }

    private void drawLand(Canvas canvas, int marginX, int marginY, boolean colored) {
        Subject subject = place == null || !colored ? null : place.subject;
        int level = 0;
        while (GAPS[level] * scale > dp) {
            level++;
        }
        visible.set(0, 0, getWidth(), getHeight());
        visible.inset(-marginX, -marginY);
        visible.offset(-left, -top);
        visible.set(visible.left / scale, visible.top / scale, visible.right / scale, visible.bottom / scale);
        canvas.saveLayer(null, null);
        canvas.translate(marginX + left, marginY + top);
        canvas.scale(scale, scale);
        land.setStrokeWidth(2 * dp / scale);
        border.setStrokeWidth(dp / scale);
        if (subject == Subject.SEA || subject == Subject.LAKE) {
            drawArea(canvas, Paint.Style.FILL);
        }
        if (colored) {
            drawTopic(canvas, each -> each.subject == Subject.SEA || each.subject == Subject.LAKE, Paint.Style.FILL);
            for (int i = 0; i < topic.size(); i++) {
                if (topic.get(i).subject == Subject.SEA) {
                    canvas.drawPath(topicOutlines.get(i), border);
                }
            }
        }
        land.setBlendMode(BlendMode.SRC);
        for (Area area : areas) {
            if (RectF.intersects(visible, area.bounds)) {
                land.setColor(area.country == null ? territoryColor : color(area.country, colored));
                land.setStyle(Paint.Style.FILL);
                canvas.drawPath(area.land(level), land);
                // Scattered islands get an outline to be seen. Android leaves gaps if it draws both at once.
                if (area.country != null && !area.country.clearShape) {
                    land.setStyle(Paint.Style.STROKE);
                    canvas.drawPath(area.land(level), land);
                }
            }
        }
        land.setBlendMode(BlendMode.SRC_ATOP);
        if (place != null && place.subject == Subject.MOUNTAINS || colored && !topicLayers.isEmpty()) {
            drawLayers(canvas, heights, markerColor, 0.42f);
        }
        for (int i = 0; colored && i < topic.size(); i++) {
            Place each = topic.get(i);
            if (each.subject == Subject.MOUNTAINS && (chosen == null || each == chosen)) {
                Path range = topicOutlines.get(i);
                canvas.save();
                canvas.clipPath(range);
                canvas.drawColor(landColor, BlendMode.SRC_ATOP);
                drawLayers(canvas, List.of(range), heightColor, 0.24f);
                drawLayers(canvas, topicLayers.get(each), heightColor, 1);
                canvas.restore();
            }
        }
        if (subject == Subject.MOUNTAINS) {
            canvas.save();
            canvas.clipPath(outline);
            canvas.drawColor(landColor, BlendMode.SRC_ATOP);
            drawLayers(canvas, List.of(outline), heightColor, 0.24f);
            drawLayers(canvas, layers, heightColor, 1);
            canvas.restore();
        } else if (subject == Subject.LAKE || subject == Subject.DESERT || subject == Subject.ISLAND) {
            drawArea(canvas, Paint.Style.FILL);
        }
        if (subject != null && place.scattered) {
            drawArea(canvas, Paint.Style.STROKE);
        }
        if (colored) {
            drawTopic(canvas, each -> Set.of(Subject.LAKE, Subject.DESERT, Subject.ISLAND).contains(each.subject),
                    Paint.Style.FILL);
            drawTopic(canvas, each -> each.scattered, Paint.Style.STROKE);
        }
        land.setBlendMode(null);
        for (Area area : areas) {
            if (RectF.intersects(visible, area.bounds)) {
                canvas.drawPath(area.borders(level), border);
            }
        }
        if (subject == Subject.RIVER) {
            land.setStrokeWidth(3 * dp / scale);
            drawArea(canvas, Paint.Style.STROKE);
        }
        if (colored) {
            land.setStrokeWidth(2.5f * dp / scale);
            drawTopic(canvas, each -> each.subject == Subject.RIVER, Paint.Style.STROKE);
        }
        canvas.restore();
    }

    private void drawTopic(Canvas canvas, Predicate<Place> wanted, Paint.Style style) {
        land.setStyle(style);
        for (int i = 0; i < topic.size(); i++) {
            Place each = topic.get(i);
            if (each != chosen && wanted.test(each)) {
                land.setColor(chosen == null ? shades[topicShades[i]] : paleColor);
                canvas.drawPath(topicOutlines.get(i), land);
            }
        }
        if (chosen != null && wanted.test(chosen)) {
            land.setColor(accentColor);
            canvas.drawPath(topicOutlines.get(topic.indexOf(chosen)), land);
        }
    }

    private int color(Country country, boolean colored) {
        if (country == selected) {
            return colored ? accentColor : landColor;
        }
        if (continent != null && country.continents.get(0) != continent) {
            return territoryColor;
        }
        Integer color = (colored ? filled : before).get(country);
        return color == null ? landColor : browsing && selected != null ? paleColor : color;
    }

    private void drawLayers(Canvas canvas, List<Path> layers, int color, float strongest) {
        float step = strongest / layers.size();
        land.setStyle(Paint.Style.FILL);
        for (int i = 0; i < layers.size(); i++) {
            land.setColor(color & 0xFFFFFF | Math.round(255 * step / (1 - i * step)) << 24);
            canvas.drawPath(layers.get(i), land);
        }
    }

    private void drawArea(Canvas canvas, Paint.Style style) {
        land.setStyle(style);
        land.setColor(accentColor);
        canvas.drawPath(outline, land);
    }

    @Override
    public void computeScroll() {
        if (fling.computeScrollOffset()) {
            left = fling.getCurrX();
            top = fling.getCurrY();
            move();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        getParent().requestDisallowInterceptTouchEvent(true);
        touches.onTouchEvent(event);
        if (event.getPointerCount() == 2) {
            pinch(event);
        } else {
            span = 0;
        }
        return true;
    }

    // ScaleGestureDetector ignores fingers that are close together, which stops most movements for zooming out.
    private void pinch(MotionEvent event) {
        float x = (event.getX(0) + event.getX(1)) / 2;
        float y = (event.getY(0) + event.getY(1)) / 2;
        float distance = Math.max(dp, (float) Math.hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1)));
        long pause = event.getEventTime() - spanTime;
        if (span == 0) {
            stop();
            growth = 0;
        } else if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            zoom(scale * distance / span, x, y);
            growth = (growth + Math.log(distance / span) / Math.max(1, pause)) / 2;
        } else if (event.getActionMasked() == MotionEvent.ACTION_POINTER_UP && pause < RESTING) {
            glide(Math.exp(growth * GLIDE / 2), x, y);
        }
        span = distance;
        spanTime = event.getEventTime();
    }

    private final class Touches extends GestureDetector.SimpleOnGestureListener {

        private boolean sliding;
        private float slideX;
        private float slideY;
        private float lastY;

        @Override
        public boolean onDown(MotionEvent event) {
            stop();
            return true;
        }

        @Override
        public boolean onSingleTapUp(MotionEvent event) {
            if (pinning) {
                pin = new float[]{(event.getX() - left) / scale, Area.latitude((event.getY() - top) / scale)};
                invalidate();
                performClick();
            }
            if (!topic.isEmpty()) {
                chosen = nearest(event.getX(), event.getY());
                outdated = true;
                invalidate();
                performClick();
                return true;
            }
            Country country = find(event.getX(), event.getY());
            if (answering && (country != null || browsing)) {
                selected = country;
                outdated = true;
                invalidate();
                performClick();
            }
            return true;
        }

        @Override
        public boolean onDoubleTapEvent(MotionEvent event) {
            float y = event.getY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    sliding = false;
                    slideX = event.getX();
                    slideY = y;
                }
                case MotionEvent.ACTION_MOVE -> {
                    if (sliding) {
                        zoom(scale * (float) Math.exp((y - lastY) / (SLIDE * dp)), slideX, slideY);
                    }
                    sliding |= Math.abs(y - slideY) > slop;
                }
                case MotionEvent.ACTION_UP -> {
                    if (!sliding) {
                        glide(DOUBLE_TAP, slideX, slideY);
                    }
                }
            }
            lastY = y;
            return true;
        }

        @Override
        public boolean onScroll(MotionEvent start, MotionEvent event, float distanceX, float distanceY) {
            left -= distanceX;
            top -= distanceY;
            move();
            return true;
        }

        @Override
        public boolean onFling(MotionEvent start, MotionEvent event, float velocityX, float velocityY) {
            if (!glide.isRunning()) {
                fling.fling((int) left, (int) top, (int) velocityX, (int) velocityY,
                        Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE);
                invalidate();
            }
            return true;
        }
    }
}
