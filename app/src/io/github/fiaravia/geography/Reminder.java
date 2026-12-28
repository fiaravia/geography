package io.github.fiaravia.geography;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;

public final class Reminder extends BroadcastReceiver {

    private static final LocalTime TIME = LocalTime.of(18, 0);
    // Android allows no shorter window without another permission.
    private static final int WINDOW = 600_000;

    private static final String WANTED = "reminder";
    private static final String CHANNEL = "daily";

    static boolean isWanted(Context context) {
        return QuizActivity.store(context).getBoolean(WANTED, false);
    }

    static boolean isAllowed(Context context) {
        return notifications(context).areNotificationsEnabled();
    }

    static boolean isOn(Context context) {
        return isWanted(context) && isAllowed(context);
    }

    static void want(Context context, boolean wanted) {
        QuizActivity.store(context).edit().putBoolean(WANTED, wanted).apply();
        plan(context);
    }

    static long next() {
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime next = now.with(TIME);
        return (next.isAfter(now) ? next : next.plusDays(1)).toInstant().toEpochMilli();
    }

    static void plan(Context context) {
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0, new Intent(context, Reminder.class),
                PendingIntent.FLAG_IMMUTABLE);
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (isOn(context)) {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, next(), WINDOW, alarm);
        } else {
            alarms.cancel(alarm);
        }
    }

    static void clear(Context context) {
        notifications(context).cancelAll();
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        int answered = QuizActivity.dailyGrades(QuizActivity.store(context), LocalDate.now().toEpochDay()).size();
        if (intent.getAction() == null && isOn(context) && answered < Question.DAILY) {
            send(context);
        }
        plan(context);
    }

    private static void send(Context context) {
        Context texts = Language.apply(context);
        String title = texts.getString(R.string.daily);
        Intent home = new Intent(context, HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        Intent daily = new Intent(context, QuizActivity.class).putExtra(QuizActivity.DAILY, true);
        notifications(context).createNotificationChannel(
                new NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_DEFAULT));
        notifications(context).notify(0, new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.earth)
                .setContentTitle(title)
                .setContentText(texts.getString(R.string.reminder_text))
                .setContentIntent(PendingIntent.getActivities(context, 0, new Intent[]{home, daily},
                        PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build());
    }

    private static NotificationManager notifications(Context context) {
        return context.getSystemService(NotificationManager.class);
    }
}
