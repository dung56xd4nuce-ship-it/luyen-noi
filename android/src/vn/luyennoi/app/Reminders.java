package vn.luyennoi.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;

/** Daily study reminders: schedules the next alarm and shows the heads-up notification. */
final class Reminders {
    static final String ACTION_REMIND = "vn.luyennoi.app.REMIND";
    static final String DEFAULT_HOURS = "6,11,14,17,21";
    private static final String PREFS = "reminders";
    private static final String CHANNEL = "nhac_hoc";
    private static final int REQ_ALARM = 41;
    private static final Random RNG = new Random();

    private Reminders() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return prefs(c).getBoolean("enabled", true);
    }

    static String hours(Context c) {
        return prefs(c).getString("hours", DEFAULT_HOURS);
    }

    static void save(Context c, boolean on, String hoursCsv, String phrasesJson) {
        SharedPreferences.Editor e = prefs(c).edit().putBoolean("enabled", on);
        if (hoursCsv != null) {
            e.putString("hours", cleanHours(hoursCsv));
        }
        if (phrasesJson != null) {
            e.putString("phrases", phrasesJson.length() > 20000 ? phrasesJson.substring(0, 20000) : phrasesJson);
        }
        e.apply();
        scheduleNext(c);
    }

    static String cleanHours(String csv) {
        boolean[] seen = new boolean[24];
        StringBuilder out = new StringBuilder();
        for (String part : csv.split("[^0-9]+")) {
            if (part.isEmpty()) {
                continue;
            }
            try {
                int h = Integer.parseInt(part);
                if (h >= 0 && h < 24 && !seen[h]) {
                    seen[h] = true;
                }
            } catch (NumberFormatException ignored) {
                // skip
            }
        }
        for (int h = 0; h < 24; h++) {
            if (seen[h]) {
                if (out.length() > 0) {
                    out.append(',');
                }
                out.append(h);
            }
        }
        return out.length() == 0 ? DEFAULT_HOURS : out.toString();
    }

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION_REMIND);
        return PendingIntent.getBroadcast(c, REQ_ALARM, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Sets one alarm for the next reminder hour; each alarm schedules the following one. */
    static void scheduleNext(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        PendingIntent pi = alarmIntent(c);
        am.cancel(pi);
        if (!enabled(c)) {
            return;
        }
        long now = System.currentTimeMillis();
        long best = Long.MAX_VALUE;
        for (String part : hours(c).split(",")) {
            int h;
            try {
                h = Integer.parseInt(part.trim());
            } catch (NumberFormatException e) {
                continue;
            }
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, h);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (cal.getTimeInMillis() <= now + 30000) {
                cal.add(Calendar.DAY_OF_YEAR, 1);
            }
            best = Math.min(best, cal.getTimeInMillis());
        }
        if (best == Long.MAX_VALUE) {
            return;
        }
        boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        try {
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, pi);
        }
    }

    static void ensureChannel(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) {
            return;
        }
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Nhắc học", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Nhắc bạn luyện nói tiếng Anh theo giờ đã chọn");
        ch.enableVibration(true);
        ch.setVibrationPattern(new long[] { 0, 250, 150, 250 });
        ch.enableLights(true);
        ch.setLightColor(Color.rgb(47, 191, 113));
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }

    // ---------- messages ----------
    private static final String[][] MORNING = {
        { "☀️ Dậy chưa đấy?", "Tiếng Anh không tự chui vào đầu lúc bạn ngủ đâu. 3 câu thôi rồi đi đánh răng! 🪥" },
        { "🐓 Gà gáy rồi!", "Gà còn dậy sớm hơn bạn. Mở app nói một câu chào buổi sáng bằng tiếng Anh nào 😤" },
        { "☕ Cà phê kèm tiếng Anh?", "Uống cà phê mà không nói câu tiếng Anh nào thì phí lắm. Thử \"Good morning!\" đi 😏" },
        { "🌅 Ngày mới, câu mới", "Hôm nay định để tiếng Anh nằm im tiếp à? 5 phút thôi, chơi không? 💪" },
    };
    private static final String[][] NOON = {
        { "🍜 Ăn trưa chưa?", "Trước khi ăn, kể món mình ăn bằng tiếng Anh xem nào. \"I'm eating…\" 🤤" },
        { "⏰ 11 giờ rồi nhé", "Buổi sáng sắp hết mà miệng chưa nói câu tiếng Anh nào. Gỡ gạc đi! 🔥" },
        { "🤖 App đang chờ đấy", "Mình ngồi đợi cả buổi sáng rồi. Vào kể 1 chuyện sáng nay đi 👀" },
    };
    private static final String[][] AFTERNOON = {
        { "😴 Buồn ngủ hả?", "5 phút nói tiếng Anh tỉnh hơn cả ly cà phê. Thử không? ⚡" },
        { "🧠 Não đang đói", "Cho nó ăn 1 câu tiếng Anh mới đi, đừng để nó ngủ trưa mãi 🍪" },
        { "🎯 Thử thách 14h", "Nói được 3 câu tiếng Anh về công việc hôm nay không? Mình cá là không 😜" },
    };
    private static final String[][] EVENING = {
        { "🚦 Tan làm rồi!", "Đang kẹt xe hay đang lướt điện thoại? Nói tiếng Anh với mình 5 phút đi 🛵" },
        { "🏃 Còn kịp đấy", "Hôm nay mới học được bao nhiêu câu? Đừng để ngày trôi tay trắng 😬" },
        { "📣 Tiếng Anh gọi bạn", "Người nước ngoài đâu có nói tiếng Việt với bạn. Luyện thêm chút nào! 🌍" },
    };
    private static final String[][] NIGHT = {
        { "🌙 Trước khi ngủ…", "Kể lại 1 việc hôm nay bằng tiếng Anh rồi hẵng đi ngủ nhé 😌" },
        { "🦉 Cú đêm ơi", "Lướt mạng 1 tiếng được, sao không nói tiếng Anh 5 phút? 🤨" },
        { "🏆 Chốt sổ ngày hôm nay", "Thêm 1 câu nữa là hôm nay không phí. Vào chốt đi! ✅" },
    };

    private static String[] pick(int hour, Context c) {
        // sometimes quiz the learner on a phrase they are still learning
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("phrases", "[]"));
            if (arr.length() > 0 && RNG.nextInt(100) < 40) {
                JSONObject p = arr.getJSONObject(RNG.nextInt(arr.length()));
                String en = p.optString("en", "");
                if (!en.isEmpty()) {
                    String[] q = RNG.nextBoolean()
                        ? new String[] { "🤔 Còn nhớ không?", "\"" + en + "\" nghĩa là gì nhỉ? Mở app nói lại câu này xem nào 😏" }
                        : new String[] { "🔁 Ôn nhanh 1 câu", "Hôm trước bạn tập \"" + en + "\". Giờ nói lại không cần nhắc được không? 💬" };
                    return q;
                }
            }
        } catch (Exception ignored) {
            // fall back to a fixed message
        }
        String[][] pool = hour < 9 ? MORNING : hour < 13 ? NOON : hour < 16 ? AFTERNOON : hour < 19 ? EVENING : NIGHT;
        return pool[RNG.nextInt(pool.length)];
    }

    static void show(Context c, int hour) {
        ensureChannel(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        String[] m = pick(hour, c);
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setColor(Color.rgb(47, 191, 113))
                .setContentTitle(m[0])
                .setContentText(m[1])
                .setStyle(new Notification.BigTextStyle().bigText(m[1]))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        nm.notify(1001, n);
    }

    static String stateJson(Context c) {
        try {
            JSONObject o = new JSONObject();
            o.put("enabled", enabled(c));
            o.put("hours", hours(c));
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            o.put("notificationsAllowed", nm == null || nm.areNotificationsEnabled());
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            o.put("exactAlarms", Build.VERSION.SDK_INT < 31 || (am != null && am.canScheduleExactAlarms()));
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    static List<Integer> hourList(Context c) {
        List<Integer> out = new ArrayList<>();
        for (String s : hours(c).split(",")) {
            try {
                out.add(Integer.parseInt(s.trim()));
            } catch (NumberFormatException ignored) {
                // skip
            }
        }
        return out;
    }
}
