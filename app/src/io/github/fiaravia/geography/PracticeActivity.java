package io.github.fiaravia.geography;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import io.github.fiaravia.geography.Question.Answer;
import io.github.fiaravia.geography.Question.Kind;
import io.github.fiaravia.geography.Question.Subject;

import java.util.EnumMap;
import java.util.Map;

public final class PracticeActivity extends Page {

    private static final String SUBJECT = "subject";
    private static final String ANSWER = "answer";
    private static final int WIDTH = 84;
    private static final int HEIGHT = 50;

    private final Map<Subject, View> subjects = new EnumMap<>(Subject.class);
    private final Map<Answer, View> answers = new EnumMap<>(Answer.class);
    private Subject subject;
    private Answer answer;
    private boolean played;

    static Subject subject(SharedPreferences store) {
        String name = store.getString(SUBJECT, null);
        return name == null ? null : Subject.valueOf(name);
    }

    static Answer answer(SharedPreferences store) {
        String name = store.getString(ANSWER, null);
        return name == null ? null : Answer.valueOf(name);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.practice);
        setTitle(R.string.practice);
        SharedPreferences store = QuizActivity.store(this);
        subject = subject(store);
        answer = answer(store);
        Pictures pictures = new Pictures(this);
        float density = getResources().getDisplayMetrics().density;
        for (Subject each : Subject.values()) {
            View tile = addTile(R.id.subjects, each.title,
                    example(this, pictures, each, Math.round(WIDTH * density), Math.round(HEIGHT * density)));
            tile.setOnClickListener(view -> {
                subject = subject == each ? null : each;
                refresh();
            });
            subjects.put(each, tile);
        }
        for (Answer each : Answer.values()) {
            View tile = addTile(R.id.answers, each.title, picture(pictures, each));
            tile.setOnClickListener(view -> {
                answer = answer == each ? null : each;
                refresh();
            });
            answers.put(each, tile);
        }
        findViewById(R.id.start).setOnClickListener(view -> {
            store.edit()
                    .putString(SUBJECT, subject == null ? null : subject.name())
                    .putString(ANSWER, answer == null ? null : answer.name())
                    .apply();
            startActivityForResult(new Intent(this, QuizActivity.class), 0);
        });
        refresh();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        played = true;
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && played) {
            played = false;
            BadgesActivity.showNew(this);
        }
    }

    private View addTile(int grid, int title, Drawable picture) {
        ViewGroup parent = findViewById(grid);
        View tile = getLayoutInflater().inflate(R.layout.tile, parent, false);
        ImageView image = tile.findViewById(R.id.picture);
        image.setImageDrawable(picture);
        TextView text = tile.findViewById(R.id.title);
        text.setText(title);
        parent.addView(tile);
        return tile;
    }

    private void refresh() {
        if (Kind.of(subject, answer).isEmpty()) {
            answer = null;
        }
        subjects.forEach((each, tile) -> tile.setSelected(each == subject));
        answers.forEach((each, tile) -> {
            boolean fitting = !Kind.of(subject, each).isEmpty();
            tile.setSelected(each == answer);
            tile.setEnabled(fitting);
            tile.setAlpha(fitting ? 1 : 0.3f);
        });
        setTitle(R.id.subjects_title, subject == null ? R.string.see_any : R.string.see);
        setTitle(R.id.answers_title, answer == null ? R.string.give_any : R.string.give);
    }

    private void setTitle(int id, int text) {
        TextView view = findViewById(id);
        view.setText(text);
    }

    static Drawable example(Context context, Pictures pictures, Subject each, int width, int height) {
        World world = World.get(context);
        MapView map = new MapView(context, null);
        switch (each) {
            case NAME -> {
                return pictures.word(world.country("KE").name(), false);
            }
            case CAPITAL -> {
                return pictures.word(world.country("KE").capital(), true);
            }
            case FLAG -> {
                return pictures.flag(world.country("BR"));
            }
            case SHAPE -> {
                return pictures.shape(world.country("IT"));
            }
            case CITY -> {
                return pictures.city(world.place("CITY IT Milan"), true, 0);
            }
            case NEIGHBORS -> map.show(world.country("AT"));
            case ISLAND -> map.show(world.place("ISLAND Crete"));
            case RIVER -> map.show(world.place("RIVER Nile"));
            case LAKE -> map.show(world.place("LAKE Lake Victoria"));
            case SEA -> map.show(world.place("SEA Black Sea"));
            case MOUNTAINS -> map.show(world.place("MOUNTAINS Alps"));
            case DESERT -> map.show(world.place("DESERT Sahara"));
        }
        return map.picture(width, height);
    }

    private Drawable picture(Pictures pictures, Answer each) {
        World world = World.get(this);
        return switch (each) {
            case COUNTRY -> pictures.word(world.country("KE").name(), false);
            case CAPITAL -> pictures.word(world.country("KE").capital(), true);
            case FLAG -> pictures.flag(world.country("BR"));
            case SHAPE -> pictures.shape(world.country("IT"));
            case MAP -> {
                MapView view = new MapView(this, null);
                view.select(world.country("IN"));
                yield draw(view);
            }
            case NAME -> pictures.word(world.place("RIVER Nile").name(), false);
        };
    }

    private Drawable draw(MapView view) {
        float density = getResources().getDisplayMetrics().density;
        return view.picture(Math.round(WIDTH * density), Math.round(HEIGHT * density));
    }
}
