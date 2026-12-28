package io.github.fiaravia.geography;

import android.text.Layout;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class WholeWords implements ViewTreeObserver.OnPreDrawListener {

    private static final String ALIKE = "alike";
    private static final float SPARE = 0.98f;

    private static final class Seen {
        final float full;
        Layout layout;
        String words = "";

        Seen(float full) {
            this.full = full;
        }
    }

    private final View root;
    private final Map<TextView, Seen> seen = new WeakHashMap<>();

    private WholeWords(View root) {
        this.root = root;
    }

    static void keep(View root) {
        root.getViewTreeObserver().addOnPreDrawListener(new WholeWords(root));
    }

    @Override
    public boolean onPreDraw() {
        return !fit(root);
    }

    private boolean fit(View view) {
        if (view.getVisibility() == View.GONE) {
            return false;
        }
        if (view instanceof TextView || ALIKE.equals(view.getTag())) {
            List<TextView> texts = new ArrayList<>();
            collect(view, texts);
            return resize(texts);
        }
        boolean changed = false;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                changed |= fit(group.getChildAt(i));
            }
        }
        return changed;
    }

    private static void collect(View view, List<TextView> texts) {
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), texts);
            }
        } else if (view instanceof TextView text && !(view instanceof EditText)) {
            texts.add(text);
        }
    }

    private boolean resize(List<TextView> texts) {
        boolean laidOut = false;
        boolean rewritten = false;
        for (TextView text : texts) {
            Seen last = seen.computeIfAbsent(text, each -> new Seen(size(each)));
            if (text.getLayout() != last.layout) {
                laidOut = true;
                last.layout = text.getLayout();
                String words = text.getText().toString();
                rewritten |= !words.equals(last.words) && size(text) < last.full;
                last.words = words;
            }
        }
        if (!laidOut) {
            return false;
        }
        float share = 1;
        for (TextView text : texts) {
            share = Math.min(share, share(text));
        }
        if (share == 1 && !rewritten) {
            return false;
        }
        boolean changed = false;
        for (TextView text : texts) {
            changed |= setSize(text, rewritten ? seen.get(text).full : text.getTextSize() * share);
        }
        return changed;
    }

    private static boolean adapts(TextView text) {
        return text.getAutoSizeTextType() != TextView.AUTO_SIZE_TEXT_TYPE_NONE;
    }

    private static float size(TextView text) {
        return adapts(text) ? text.getAutoSizeMaxTextSize() : text.getTextSize();
    }

    private static boolean setSize(TextView text, float size) {
        float before = size(text);
        if (!adapts(text)) {
            text.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        } else if (size > text.getAutoSizeMinTextSize() + 1) {
            text.setAutoSizeTextTypeUniformWithConfiguration(text.getAutoSizeMinTextSize(), Math.round(size), 1,
                    TypedValue.COMPLEX_UNIT_PX);
        }
        return size(text) != before;
    }

    private static float share(TextView text) {
        float room = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
        if (text.getLayout() == null || room <= 0 || !breaks(text, room)) {
            return 1;
        }
        String all = text.getText().toString();
        float widest = 0;
        for (String word : text.getMaxLines() == 1 ? new String[]{all} : all.split("\\s+")) {
            widest = Math.max(widest, text.getPaint().measureText(word));
        }
        return Math.min(1, SPARE * room / widest);
    }

    private static boolean breaks(TextView text, float room) {
        Layout layout = text.getLayout();
        CharSequence words = layout.getText();
        if (text.getMaxLines() == 1 && layout.getLineCount() > 1) {
            return true;
        }
        for (int i = 0; i < layout.getLineCount(); i++) {
            int end = layout.getLineEnd(i);
            boolean inside = end > 0 && end < words.length();
            if (layout.getLineMax(i) > room + 1 || inside && Character.isLetter(words.charAt(end - 1))
                    && Character.isLetter(words.charAt(end))) {
                return true;
            }
        }
        return false;
    }
}
