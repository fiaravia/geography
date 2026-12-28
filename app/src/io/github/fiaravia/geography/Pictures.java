package io.github.fiaravia.geography;

import android.animation.ArgbEvaluator;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.RectF;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.PictureDrawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.Gravity;
import android.widget.ImageView;

import io.github.fiaravia.geography.Badge.Level;
import io.github.fiaravia.geography.Question.Grade;
import io.github.fiaravia.geography.Question.Subject;
import io.github.fiaravia.geography.World.Country;
import io.github.fiaravia.geography.World.Line;
import io.github.fiaravia.geography.World.Place;
import io.github.fiaravia.geography.World.Subdivision;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

final class Pictures {

    private static final int SIZE = 1000;
    private static final int THIN = 3;
    private static final int MEDIUM = 6;
    private static final int THICK = 12;
    private static final int COURSE = 8;
    private static final int DOT = 24;
    private static final int WORDS = 100;
    private static final int LARGE_LABEL = 44;
    private static final int SMALL_LABEL = 32;
    private static final int GRID = 330;
    private static final float[] COURSES = {2, 4, 8};
    private static final float[] STRENGTHS = {0.5f, 0.75f, 1};
    private static final int SIGN = 540;
    private static final int ISLANDS = 34;
    private static final int EDGE = 9;
    private static final int GAP = 27;
    private static final int LARGE_COIN = 580;
    private static final int SMALL_COIN = 78;
    private static final int MARGIN = 40;

    private final RectF sign = new RectF((SIZE - SIGN) / 2f, (SIZE - SIGN) / 2f, (SIZE + SIGN) / 2f,
            (SIZE + SIGN) / 2f);
    private final Context context;
    private final Paint shape = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final int background;
    private final int neutral;
    private final int accent;
    private final int pale;
    private final int faint;
    private final int dim;
    private final float density;

    Pictures(Context context) {
        this.context = context;
        density = context.getResources().getDisplayMetrics().density;
        TypedArray colors = context.obtainStyledAttributes(
                new int[]{android.R.attr.colorControlHighlight, android.R.attr.colorButtonNormal,
                        android.R.attr.colorAccent,
                        android.R.attr.textColorPrimary, android.R.attr.colorBackground});
        background = colors.getColor(4, 0);
        neutral = colors.getColor(1, 0);
        accent = colors.getColor(2, 0);
        pale = (int) new ArgbEvaluator().evaluate(MapView.PALE, neutral, accent);
        faint = (int) new ArgbEvaluator().evaluate(MapView.PALE, background, neutral);
        dim = (int) new ArgbEvaluator().evaluate(1.5f * MapView.PALE, background, neutral);
        shape.setColor(accent);
        shape.setStrokeJoin(Paint.Join.ROUND);
        shape.setStrokeCap(Paint.Cap.ROUND);
        frame.setColor(colors.getColor(0, 0));
        frame.setStyle(Paint.Style.STROKE);
        words.setColor(colors.getColor(3, 0));
        words.setTextAlign(Paint.Align.CENTER);
        colors.recycle();
    }

    Drawable flag(Country country) {
        Bitmap bitmap = BitmapFactory.decodeByteArray(country.flag, 0, country.flag.length);
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        return record(width, height, canvas -> {
            canvas.drawBitmap(bitmap, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
            frame.setStrokeWidth(2);
            canvas.drawRect(0, 0, width, height, frame);
        });
    }

    Drawable pieces(Country country, List<Integer> shown) {
        Bitmap bitmap = BitmapFactory.decodeByteArray(country.flag, 0, country.flag.length);
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        return record(width, height, canvas -> {
            Paint cover = new Paint();
            cover.setColor(neutral);
            for (int i = 0; i < Question.PIECES; i++) {
                RectF piece = new RectF(i % 3 * width / 3f, i / 3 * height / 2f, (i % 3 + 1) * width / 3f,
                        (i / 3 + 1) * height / 2f);
                piece.inset(1.5f, 1.5f);
                canvas.save();
                canvas.clipRect(piece);
                if (shown.contains(i)) {
                    canvas.drawBitmap(bitmap, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
                } else {
                    canvas.drawPaint(cover);
                }
                canvas.restore();
            }
        });
    }

    int piece(ImageView view, float x, float y) {
        float[] point = {x, y};
        Matrix matrix = new Matrix();
        view.getImageMatrix().invert(matrix);
        matrix.mapPoints(point);
        int column = (int) Math.floor(3 * point[0] / view.getDrawable().getIntrinsicWidth());
        int row = (int) Math.floor(2 * point[1] / view.getDrawable().getIntrinsicHeight());
        return column < 0 || column > 2 || row < 0 || row > 1 ? -1 : 3 * row + column;
    }

    Drawable shape(Country country) {
        return shape(country, false, 0);
    }

    Drawable shape(Country country, boolean mirrored, float degrees) {
        Matrix matrix = new Matrix();
        matrix.setScale(mirrored ? -1 : 1, 1);
        matrix.postRotate(degrees);
        Path path = outline(country);
        path.transform(matrix);
        return draw(path, Paint.Style.FILL_AND_STROKE, country.clearShape ? THIN : THICK);
    }

    Drawable check() {
        int size = Math.round(32 * density);
        Path path = new Path();
        path.moveTo(0.2f * size, 0.5f * size);
        path.lineTo(0.4f * size, 0.7f * size);
        path.lineTo(0.8f * size, 0.3f * size);
        return new ClipDrawable(record(size, size, canvas -> {
            shape.setStyle(Paint.Style.STROKE);
            shape.setColor(background);
            shape.setStrokeWidth(9 * density);
            canvas.drawPath(path, shape);
            shape.setColor(accent);
            shape.setStrokeWidth(3 * density);
            canvas.drawPath(path, shape);
        }), Gravity.START, ClipDrawable.HORIZONTAL);
    }

    Drawable coin(Badge badge) {
        World world = World.get(context);
        if (badge.continent != null) {
            RectF box = MapView.box(badge.continent);
            Path land = MapView.land(badge.continent);
            Matrix matrix = new Matrix();
            matrix.setTranslate(-box.centerX(), -box.centerY());
            float scale = (SIGN / box.width() + SIGN / box.height()) / 2;
            matrix.postScale(scale, scale);
            matrix.postTranslate(SIZE / 2f, SIZE / 2f);
            land.transform(matrix);
            Path inside = new Path();
            inside.addCircle(SIZE / 2f, SIZE / 2f, 0.66f * SIGN, Path.Direction.CW);
            return coin(badge.level(), (canvas, color) -> {
                canvas.save();
                canvas.clipPath(inside);
                stamp(land, THIN).accept(canvas, color);
                canvas.restore();
            });
        }
        if (badge.country != null) {
            return coin(badge.level(),
                    stamp(fitted(outline(badge.country)), badge.country.clearShape ? THIN : ISLANDS));
        }
        if (badge.subject == Subject.SHAPE) {
            return coin(badge.level(), stamp(fitted(outline(world.country("IT"))), THIN));
        }
        if (badge.subject == Subject.NEIGHBORS) {
            Country spain = world.country("ES");
            Path neighbor = outline(spain, world.country("PT").rings, line -> true);
            Path both = outline(spain);
            both.addPath(neighbor);
            Matrix matrix = new Matrix();
            matrix.setRectToRect(boundsOf(both), sign, Matrix.ScaleToFit.CENTER);
            neighbor.transform(matrix);
            both.transform(matrix);
            Paint gap = new Paint(Paint.ANTI_ALIAS_FLAG);
            gap.setBlendMode(BlendMode.CLEAR);
            gap.setStyle(Paint.Style.STROKE);
            gap.setStrokeWidth(2 * GAP);
            return coin(badge.level(), (canvas, color) -> {
                canvas.saveLayer(null, null);
                stamp(both, THIN).accept(canvas, color);
                canvas.drawPath(neighbor, gap);
                stamp(neighbor, THIN).accept(canvas, color);
                canvas.restore();
            });
        }
        return coin(badge.level(), stamp(badge.subject));
    }

    Drawable coin(Level level) {
        return coin(level, stamp(Subject.CAPITAL));
    }

    private Drawable coin(Level level, ObjIntConsumer<Canvas> stamp) {
        float middle = SIZE / 2f;
        return record(SIZE, SIZE, canvas -> {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(level == Level.NONE ? dim : level.dark);
            canvas.drawCircle(middle, middle, 0.98f * middle, paint);
            paint.setColor(level == Level.NONE ? faint : level.face);
            canvas.drawCircle(middle, middle, 0.92f * middle, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(level == Level.NONE ? dim : level.line);
            if (level == Level.WOOD) {
                paint.setStrokeWidth(0.02f * middle);
                for (float ring : new float[]{0.8f, 0.6f, 0.4f, 0.2f}) {
                    canvas.drawCircle((1 - 0.05f * (1 - ring)) * middle, (1 + 0.08f * (1 - ring)) * middle,
                            ring * middle, paint);
                }
            } else {
                paint.setStrokeWidth(0.035f * middle);
                canvas.drawCircle(middle, middle, 0.8f * middle, paint);
            }
            if (level.compareTo(Level.BRONZE) >= 0) {
                canvas.save();
                canvas.translate(-EDGE, -EDGE);
                stamp.accept(canvas, level.line);
                canvas.restore();
            }
            stamp.accept(canvas, level == Level.NONE ? neutral : level.dark);
        });
    }

    PictureDrawable card(Badge badge) {
        Drawable coin = coin(badge);
        return record(SIZE, SIZE, canvas -> {
            canvas.drawColor(background);
            canvas.translate(MARGIN, 0);
            float room = SIZE - 2 * MARGIN;
            place(canvas, coin, (room - LARGE_COIN) / 2, 85, LARGE_COIN);
            write(canvas, badge.name(), room, 790, 90);
            canvas.saveLayerAlpha(null, 180);
            write(canvas, badge.title(), room, 855, 46);
            write(canvas, context.getString(R.string.app_name), room, 950, 34);
            canvas.restore();
        });
    }

    PictureDrawable collection() {
        MapView map = new MapView(context, null);
        map.show(map.badges(level -> level.face));
        Drawable world = map.picture(SIZE - 2 * MARGIN, 600);
        world.setBounds(MARGIN, MARGIN, SIZE - MARGIN, MARGIN + 600);
        return record(SIZE, 800, canvas -> {
            canvas.drawColor(background);
            world.draw(canvas);
            words.setTextSize(50);
            for (Level level : Level.values()) {
                String count = context.getString(R.string.number, Badge.count(context, level));
                float width = SMALL_COIN + GAP + words.measureText(count);
                float start = SIZE * (4.5f - level.ordinal()) / 4 - width / 2;
                if (level != Level.NONE) {
                    place(canvas, coin(level), start, 675, SMALL_COIN);
                    canvas.drawText(count, start + (width + SMALL_COIN + GAP) / 2, 732, words);
                }
            }
        });
    }

    private static void place(Canvas canvas, Drawable coin, float x, float y, float size) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(size / SIZE, size / SIZE);
        coin.setBounds(0, 0, SIZE, SIZE);
        coin.draw(canvas);
        canvas.restore();
    }

    private static ObjIntConsumer<Canvas> stamp(Path path, float width) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(width);
        return (canvas, color) -> {
            paint.setColor(color);
            canvas.drawPath(path, paint);
        };
    }

    private ObjIntConsumer<Canvas> stamp(Subject subject) {
        Drawable signs = context.getDrawable(R.drawable.signs).mutate();
        signs.setLevel(subject.ordinal());
        signs.setBounds((SIZE - SIGN) / 2, (SIZE - SIGN) / 2, (SIZE + SIGN) / 2, (SIZE + SIGN) / 2);
        return (canvas, color) -> {
            signs.setTint(color);
            signs.draw(canvas);
        };
    }

    Drawable day(String letter, boolean played, boolean today) {
        int size = Math.round(32 * density);
        float edge = 1.5f * density;
        return record(size, size, canvas -> {
            Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
            circle.setColor(played || today ? accent : neutral & 0x66FFFFFF);
            circle.setStyle(today && !played ? Paint.Style.STROKE : Paint.Style.FILL);
            circle.setStrokeWidth(edge);
            canvas.drawCircle(size / 2f, size / 2f, today && !played ? (size - edge) / 2 : size / 2f, circle);
            Paint text = new Paint(words);
            text.setTextSize(Math.min(size / 2f, 14 * density * context.getResources().getConfiguration().fontScale));
            text.setColor(played ? background : today ? accent : words.getColor());
            text.setAlpha(played || today ? 255 : 180);
            canvas.drawText(letter, size / 2f, (size - text.ascent() - text.descent()) / 2, text);
        });
    }

    Drawable square(Grade grade) {
        int size = Math.round(20 * density);
        return record(size, size, canvas -> {
            Paint square = new Paint(Paint.ANTI_ALIAS_FLAG);
            square.setColor(accent);
            float edge = 2 * density;
            float top = grade == Grade.RIGHT ? edge : grade == Grade.CLOSE ? size / 2f : size - edge;
            canvas.drawRect(edge, top, size - edge, size - edge, square);
            square.setStyle(Paint.Style.STROKE);
            square.setStrokeWidth(edge);
            canvas.drawRect(edge, edge, size - edge, size - edge, square);
        });
    }

    Drawable coast(Country country) {
        return draw(outline(country, country.rings, Line::coast), Paint.Style.STROKE, MEDIUM);
    }

    Drawable subdivisions(Country country, List<Integer> shown, boolean whole) {
        Path land = outline(country);
        RectF bounds = boundsOf(land);
        Matrix matrix = fit(bounds, THICK / 2f);
        land.transform(matrix);
        List<Path> parts = new ArrayList<>();
        for (Subdivision part : country.subdivisions()) {
            Path path = outline(country, part.rings(), line -> true);
            path.transform(matrix);
            parts.add(path);
        }
        return record(Math.round(bounds.width()), Math.round(bounds.height()), canvas -> {
            canvas.saveLayer(null, null);
            shape.setStyle(Paint.Style.FILL);
            canvas.drawPath(land, shape);
            Paint others = new Paint();
            others.setColor(neutral);
            others.setBlendMode(whole ? BlendMode.SRC_ATOP : BlendMode.CLEAR);
            Paint gap = new Paint(Paint.ANTI_ALIAS_FLAG);
            gap.setBlendMode(BlendMode.CLEAR);
            gap.setStyle(Paint.Style.STROKE);
            gap.setStrokeWidth(MEDIUM);
            for (int i = 0; i < parts.size(); i++) {
                if (!shown.contains(i)) {
                    canvas.drawPath(parts.get(i), others);
                }
            }
            parts.forEach(path -> canvas.drawPath(path, gap));
            canvas.restore();
        });
    }

    Drawable group(List<Country> all, List<Country> found, List<Country> wrong, boolean whole) {
        Country middle = all.get(0);
        Path land = new Path();
        all.forEach(each -> land.addPath(outline(middle, each.rings, line -> true)));
        RectF bounds = boundsOf(land);
        float size = Math.max(bounds.width(), bounds.height());
        bounds.inset((bounds.width() - size) / 2, (bounds.height() - size) / 2);
        Matrix matrix = fit(bounds, THICK);
        land.transform(matrix);
        List<Country> named = new ArrayList<>(wrong);
        named.removeIf(each -> Collections.disjoint(each.neighbors, all));
        all.stream().filter(each -> whole || found.contains(each)).forEach(named::add);
        ToIntFunction<Country> color = each -> found.contains(each) ? accent : all.contains(each) ? pale : faint;
        return record(SIZE, SIZE, canvas -> {
            shape.setStyle(Paint.Style.FILL_AND_STROKE);
            shape.setStrokeWidth(THIN);
            shape.setColor(neutral);
            canvas.drawPath(land, shape);
            Path borders = new Path();
            Map<Country, Float> widths = new HashMap<>();
            for (Country each : named) {
                Path path = outline(middle, each.rings, line -> true);
                path.transform(matrix);
                shape.setColor(color.applyAsInt(each));
                canvas.drawPath(path, shape);
                borders.addPath(outline(middle, each.rings, line -> !line.coast()));
                widths.put(each, boundsOf(path).width() * 0.8f);
            }
            borders.transform(matrix);
            shape.setStyle(Paint.Style.STROKE);
            shape.setStrokeWidth(MEDIUM);
            shape.setColor(background);
            canvas.drawPath(borders, shape);
            shape.setColor(accent);
            for (Country each : named) {
                float[] point = project(middle, each.labelLongitude, each.labelLatitude);
                matrix.mapPoints(point);
                if (bounds.contains(point[0], point[1])) {
                    label(canvas, each.name(), point, widths.get(each),
                            all.contains(each) ? background : words.getColor(), color.applyAsInt(each));
                }
            }
        });
    }

    private void label(Canvas canvas, String name, float[] point, float room, int color, int rim) {
        TextPaint text = new TextPaint(words);
        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(LARGE_LABEL);
        float word = (float) Stream.of(name.split(" ")).mapToDouble(text::measureText).max().getAsDouble();
        text.setTextSize(Math.max(SMALL_LABEL, Math.min(LARGE_LABEL, LARGE_LABEL * room / word)));
        float least = word * text.getTextSize() / LARGE_LABEL;
        int width = (int) Math.ceil(Math.max(least, Math.min(room, text.measureText(name))));
        StaticLayout lines = StaticLayout.Builder.obtain(name, 0, name.length(), text, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
        canvas.save();
        canvas.translate(Math.max(THICK, Math.min(SIZE - THICK - width, point[0] - width / 2f)),
                point[1] - lines.getHeight() / 2f);
        text.setStyle(Paint.Style.STROKE);
        text.setStrokeJoin(Paint.Join.ROUND);
        text.setStrokeWidth(THICK);
        text.setColor(rim);
        lines.draw(canvas);
        text.setStyle(Paint.Style.FILL);
        text.setColor(color);
        lines.draw(canvas);
        canvas.restore();
    }

    Drawable named(Country country, Country other) {
        Path path = outline(country);
        RectF bounds = boundsOf(path);
        RectF others = boundsOf(outline(other));
        double size = Math.max(bounds.width(), bounds.height()) / stretch(country);
        double otherSize = Math.max(others.width(), others.height()) / stretch(other);
        float scale = (float) ((SIZE - THICK) / Math.max(size, otherSize) / stretch(country));
        Matrix matrix = new Matrix();
        matrix.setTranslate(-bounds.centerX(), -bounds.centerY());
        matrix.postScale(scale, scale);
        matrix.postTranslate(SIZE / 2f, SIZE / 2f);
        path.transform(matrix);
        return record(SIZE, SIZE + 2 * WORDS, canvas -> {
            shape.setStyle(Paint.Style.FILL);
            canvas.drawPath(path, shape);
            write(canvas, country.name(), SIZE, SIZE + 1.5f * WORDS, WORDS);
        });
    }

    Drawable city(Place city, boolean small, int direction) {
        Country country = city.countries.get(0);
        float size = small ? 2 * DOT : DOT;
        Path land = outline(country);
        float[] place = city.lines()[0];
        float[] dot = project(country, place[0], place[1]);
        RectF bounds = boundsOf(land);
        bounds.union(dot[0], dot[1]);
        float reach = direction * Math.max(bounds.width(), bounds.height() / 2);
        bounds.union(dot[0] + reach, dot[1]);
        Matrix matrix = fit(bounds, size);
        land.transform(matrix);
        matrix.mapPoints(dot);
        float end = dot[0] + matrix.mapRadius(reach);
        return record(Math.round(bounds.width()), Math.round(bounds.height()), canvas -> {
            shape.setColor(neutral);
            shape.setStyle(Paint.Style.FILL);
            canvas.drawPath(land, shape);
            shape.setColor(accent);
            canvas.drawCircle(dot[0], dot[1], size, shape);
            if (direction != 0) {
                float tip = dot[0] + direction * Math.abs(end - dot[0]);
                shape.setStyle(Paint.Style.STROKE);
                shape.setStrokeWidth(COURSE);
                canvas.drawLine(dot[0], dot[1], tip, dot[1], shape);
                canvas.drawLine(tip, dot[1], tip - direction * DOT, dot[1] - DOT, shape);
                canvas.drawLine(tip, dot[1], tip - direction * DOT, dot[1] + DOT, shape);
            }
        });
    }

    Drawable waters(Country country) {
        ByteBuffer data = country.waters.duplicate();
        Path lakes = readPath(data);
        List<Path> rivers = List.of(readPath(data), readPath(data), readPath(data));
        RectF bounds = boundsOf(lakes);
        rivers.forEach(path -> bounds.union(boundsOf(path)));
        Matrix matrix = fit(bounds, THICK);
        lakes.transform(matrix);
        rivers.forEach(path -> path.transform(matrix));
        return record(Math.round(bounds.width()), Math.round(bounds.height()), canvas -> {
            shape.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < rivers.size(); i++) {
                shape.setStrokeWidth(COURSES[i]);
                shape.setAlpha(Math.round(255 * STRENGTHS[i]));
                canvas.drawPath(rivers.get(i), shape);
            }
            shape.setAlpha(255);
            shape.setStyle(Paint.Style.FILL);
            canvas.drawPath(lakes, shape);
        });
    }

    private static Path readPath(ByteBuffer data) {
        Path path = new Path();
        path.setFillType(Path.FillType.EVEN_ODD);
        float x = 0.5f;
        float y = 0.5f;
        for (int lines = World.number(data); lines > 0; lines--) {
            int count = World.number(data);
            for (int i = 0; i < count; i++) {
                x += World.signed(data);
                y += World.signed(data);
                if (i == 0) {
                    path.moveTo(x * SIZE / GRID, y * SIZE / GRID);
                } else {
                    path.lineTo(x * SIZE / GRID, y * SIZE / GRID);
                }
            }
        }
        return path;
    }

    Drawable word(String word, boolean capital) {
        return record(5 * WORDS, 3 * WORDS, canvas -> {
            if (capital) {
                Path star = new Path();
                for (int i = 0; i < 10; i++) {
                    double angle = i * Math.PI / 5;
                    double radius = WORDS * (i % 2 == 0 ? 0.6 : 0.25);
                    float x = (float) (2.5f * WORDS + radius * Math.sin(angle));
                    float y = (float) (0.8f * WORDS - radius * Math.cos(angle));
                    if (i == 0) {
                        star.moveTo(x, y);
                    } else {
                        star.lineTo(x, y);
                    }
                }
                star.close();
                shape.setStyle(Paint.Style.FILL);
                canvas.drawPath(star, shape);
            }
            write(canvas, word, 5 * WORDS, (capital ? 2.5f : 1.9f) * WORDS, WORDS);
        });
    }

    private void write(Canvas canvas, String text, float width, float baseline, float size) {
        words.setTextSize(size);
        words.setTextSize(Math.min(size, size * width / words.measureText(text)));
        canvas.drawText(text, width / 2, baseline, words);
    }

    private Drawable draw(Path path, Paint.Style style, float width) {
        RectF bounds = boundsOf(path);
        path.transform(fit(bounds, THICK / 2f));
        return record(Math.round(bounds.width()), Math.round(bounds.height()), canvas -> {
            shape.setStyle(style);
            shape.setStrokeWidth(width);
            canvas.drawPath(path, shape);
        });
    }

    private Path fitted(Path path) {
        Matrix matrix = new Matrix();
        matrix.setRectToRect(boundsOf(path), sign, Matrix.ScaleToFit.CENTER);
        path.transform(matrix);
        return path;
    }

    private static RectF boundsOf(Path path) {
        RectF bounds = new RectF();
        path.computeBounds(bounds, true);
        return bounds;
    }

    private static Matrix fit(RectF bounds, float margin) {
        float scale = (SIZE - 2 * margin) / Math.max(bounds.width(), bounds.height());
        Matrix matrix = new Matrix();
        matrix.setTranslate(-bounds.left, -bounds.top);
        matrix.postScale(scale, scale);
        matrix.postTranslate(margin, margin);
        bounds.set(0, 0, bounds.width() * scale + 2 * margin, bounds.height() * scale + 2 * margin);
        return matrix;
    }

    private static Path outline(Country country) {
        return outline(country, country.rings, line -> true);
    }

    private static Path outline(Country middle, Line[][] rings, Predicate<Line> shown) {
        Path path = new Path();
        for (Line[] ring : rings) {
            boolean drawing = false;
            for (Line line : ring) {
                if (shown.test(line)) {
                    addLine(path, middle, line.points(), drawing);
                }
                drawing = shown.test(line);
            }
            if (Stream.of(ring).allMatch(shown)) {
                path.close();
            }
        }
        return path;
    }

    private static void addLine(Path path, Country country, float[] points, boolean drawing) {
        for (int i = 0; i < points.length; i += 2) {
            float[] point = project(country, points[i], points[i + 1]);
            if (drawing || i > 0) {
                path.lineTo(point[0], point[1]);
            } else {
                path.moveTo(point[0], point[1]);
            }
        }
    }

    private static float[] project(Country country, float x, float y) {
        double east = Math.IEEEremainder(x - country.longitude, 360);
        return new float[]{(float) Math.toRadians(east), (float) (height(country.latitude) - height(y))};
    }

    private static double height(float latitude) {
        return Math.log(Math.tan(Math.toRadians(45 + latitude / 2)));
    }

    private static double stretch(Country country) {
        double drawn = 0;
        double real = 0;
        for (Line[] ring : country.rings) {
            float[] points = Line.join(ring);
            for (int i = 0; i < points.length; i += 2) {
                int j = (i + 2) % points.length;
                double width = points[j] - points[i];
                drawn += width * (height(points[i + 1]) + height(points[j + 1]));
                real += width * (Math.sin(Math.toRadians(points[i + 1])) + Math.sin(Math.toRadians(points[j + 1])));
            }
        }
        return Math.sqrt(drawn / real);
    }

    private static PictureDrawable record(int width, int height, Consumer<Canvas> drawing) {
        Picture picture = new Picture();
        drawing.accept(picture.beginRecording(width, height));
        picture.endRecording();
        return new PictureDrawable(picture);
    }
}
