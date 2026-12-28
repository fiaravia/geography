package io.github.fiaravia.geography;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;

final class Sheet extends Dialog {

    final ViewGroup content;

    @SuppressWarnings("deprecation")
    Sheet(Activity activity) {
        super(activity, R.style.Sheet);
        setContentView(R.layout.sheet);
        WholeWords.keep(getWindow().getDecorView());
        content = findViewById(R.id.content);
        View beside = findViewById(R.id.beside);
        View sheet = findViewById(R.id.sheet);
        beside.setOnClickListener(view -> cancel());
        findViewById(R.id.close).setOnClickListener(view -> cancel());
        beside.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(0, insets.getStableInsetTop(), 0, 0);
            sheet.setPadding(0, 0, 0, insets.getStableInsetBottom());
            return insets;
        });
        StudyActivity.pullDown(findViewById(R.id.handle), sheet, away -> {
            if (away) {
                cancel();
            } else {
                sheet.animate().translationY(0).setDuration(Effects.SLIDE)
                        .setInterpolator(new DecelerateInterpolator());
            }
        });
    }

    void setHeading(String text) {
        TextView heading = findViewById(R.id.heading);
        heading.setText(text);
        heading.setVisibility(View.VISIBLE);
    }

    void setAction(int text, Runnable action) {
        Button button = findViewById(R.id.action);
        button.setText(text);
        button.setVisibility(View.VISIBLE);
        button.setOnClickListener(view -> action.run());
    }

    void add(String title, String text) {
        View row = getLayoutInflater().inflate(R.layout.row, content, false);
        StudyActivity.fill(row, null, title, text, false);
        content.addView(row);
    }

    void add(String title, String text, Drawable picture) {
        add(title, text);
        ImageView image = new ImageView(getContext());
        image.setImageDrawable(picture);
        float density = getContext().getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(MATCH_PARENT,
                Math.round(CountryPage.MAP * density));
        place.setMargins(Math.round(24 * density), Math.round(8 * density), Math.round(24 * density), 0);
        content.addView(image, place);
    }
}
