package io.github.fiaravia.geography;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import io.github.fiaravia.geography.World.Country;

import java.util.List;
import java.util.Random;

final class Effects {

    static final int SLIDE = 250;

    private static final int PIECES = 130;
    private static final int BURSTS = 6;
    private static final int SPARKS = 24;

    private Effects() {
    }

    static void slide(View page, View next, Runnable end) {
        int width = page.getWidth();
        next.setTranslationX(width);
        next.animate().translationX(0).setDuration(SLIDE).setInterpolator(new DecelerateInterpolator());
        page.animate().translationX(-width).setDuration(SLIDE).setInterpolator(new DecelerateInterpolator())
                .withEndAction(end);
    }

    static Animator check(View view, Drawable mark) {
        view.setForeground(mark);
        view.setForegroundGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        return ObjectAnimator.ofInt(mark, "level", 0, 10000).setDuration(300);
    }

    static Animator shake(View view, boolean wrong) {
        float way = 12 * view.getResources().getDisplayMetrics().density;
        boolean canReject = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
        view.performHapticFeedback(canReject ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS);

        AnimatorSet effect = new AnimatorSet();
        ObjectAnimator shake = ObjectAnimator.ofFloat(view, View.TRANSLATION_X, 0, -way, way, -way / 2, way / 2, 0);
        if (wrong) {
            effect.playSequentially(shake.setDuration(350), fadeToGray(view).setDuration(400));
        } else {
            effect.play(shake.setDuration(350));
        }
        return effect;
    }

    private static ValueAnimator fadeToGray(View view) {
        Paint paint = new Paint();
        ColorMatrix colors = new ColorMatrix();
        ValueAnimator fade = ValueAnimator.ofFloat(1, 0);
        fade.addUpdateListener(step -> {
            float color = (float) step.getAnimatedValue();
            colors.setSaturation(color);
            paint.setColorFilter(new ColorMatrixColorFilter(colors));
            view.setLayerType(View.LAYER_TYPE_HARDWARE, paint);
            view.setAlpha(0.3f + 0.7f * color);
        });
        return fade;
    }

    static Animator pop(View view) {
        return ObjectAnimator.ofPropertyValuesHolder(view,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1, 1.25f, 0.95f, 1),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1, 1.25f, 0.95f, 1)).setDuration(500);
    }

    static Animator party(View screen, List<Country> countries, boolean fireworks) {
        Party party = new Party(countries, screen.getResources().getDisplayMetrics().density, fireworks);
        ValueAnimator effect = ValueAnimator.ofFloat(0, 1).setDuration(2200);
        effect.setInterpolator(new LinearInterpolator());
        effect.addUpdateListener(step -> party.moveTo((float) step.getAnimatedValue()));
        effect.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationStart(Animator animation) {
                party.setBounds(0, 0, screen.getWidth(), screen.getHeight());
                screen.getOverlay().add(party);
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                screen.getOverlay().remove(party);
            }
        });
        return effect;
    }

    private static final class Party extends Drawable {

        private final List<Country> countries;
        private final float density;
        private final boolean fireworks;
        private final long seed = new Random().nextLong();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float time;

        Party(List<Country> countries, float density, boolean fireworks) {
            this.countries = countries;
            this.density = density;
            this.fireworks = fireworks;
        }

        void moveTo(float time) {
            this.time = time;
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            Random random = new Random(seed);
            if (fireworks) {
                drawFireworks(canvas, random, getBounds().width(), getBounds().height());
            } else {
                drawConfetti(canvas, random, getBounds().width(), getBounds().height());
            }
        }

        private void drawFireworks(Canvas canvas, Random random, int width, int height) {
            for (int i = 0; i < BURSTS; i++) {
                float x = (0.15f + random.nextFloat() * 0.7f) * width;
                float y = (0.12f + random.nextFloat() * 0.38f) * height;
                float size = (70 + random.nextFloat() * 50) * density;
                float age = Math.max(0, Math.min(1, (time - i * 0.09f) / 0.55f));
                double reach = size * (1 - Math.pow(1 - age, 3));
                for (int j = 0; j < SPARKS; j++) {
                    paint.setColor(pickColor(random));
                    paint.setAlpha(Math.round(255 * (1 - age * age)));
                    double angle = 2 * Math.PI * j / SPARKS;
                    double distance = j % 2 == 0 ? reach : reach * 0.65;
                    if (age > 0) {
                        canvas.drawCircle((float) (x + distance * Math.cos(angle)),
                                (float) (y + distance * Math.sin(angle) + size * age * age / 2), 4 * density, paint);
                    }
                }
            }
        }

        private void drawConfetti(Canvas canvas, Random random, int width, int height) {
            for (int i = 0; i < PIECES; i++) {
                paint.setColor(pickColor(random));
                float x = random.nextFloat() * width + (random.nextFloat() - 0.5f) * 80 * density * time;
                float start = random.nextFloat() * 0.35f;
                float speed = 1.6f + random.nextFloat() * 0.8f;
                float turns = (random.nextFloat() - 0.5f) * 1800 * time;
                float size = (4 + random.nextFloat() * 3) * density;
                canvas.save();
                canvas.translate(x, (time - start) * speed * height - size);
                canvas.rotate(turns);
                canvas.scale(1, (float) Math.cos(Math.toRadians(turns * 1.7f)));
                canvas.drawRect(-size / 2, -size, size / 2, size, paint);
                canvas.restore();
            }
        }

        private int pickColor(Random random) {
            Country country = countries.get(random.nextInt(countries.size()));
            int choice = random.nextInt(100);
            for (int i = 0; i < country.colors.length; i++) {
                choice -= country.shares[i];
                if (choice < 0) {
                    return country.colors[i];
                }
            }
            return country.colors[0];
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
