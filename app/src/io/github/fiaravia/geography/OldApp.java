package io.github.fiaravia.geography;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

import java.util.Map;
import java.util.Set;

final class OldApp {

    private static final Uri PROGRESS = Uri.parse("content://app.world.progress");
    private static final String MOVED = "moved";

    private OldApp() {
    }

    static void takeOver(Context context) {
        SharedPreferences store = QuizActivity.store(context);
        Map<String, ?> progress = store.getBoolean(MOVED, false) ? null : read(context);
        if (progress == null) {
            return;
        }
        SharedPreferences.Editor editor = store.edit().putBoolean(MOVED, true);
        progress.forEach((key, value) -> put(editor, key, value));
        editor.commit();
    }

    @SuppressWarnings({"deprecation", "unchecked"})
    private static Map<String, ?> read(Context context) {
        try {
            Bundle answer = context.getContentResolver().call(PROGRESS, "", null, null);
            return answer == null ? null : (Map<String, ?>) answer.getSerializable("progress");
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static void put(SharedPreferences.Editor editor, String key, Object value) {
        if (value instanceof Integer number) {
            editor.putInt(key, number);
        } else if (value instanceof Long number) {
            editor.putLong(key, number);
        } else if (value instanceof Boolean yes) {
            editor.putBoolean(key, yes);
        } else if (value instanceof Set<?> texts) {
            editor.putStringSet(key, (Set<String>) texts);
        } else {
            editor.putString(key, (String) value);
        }
    }
}
