package at.spengergasse.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SpengergasseWidgetProvider extends AppWidgetProvider {

    private static final String ACTION_REFRESH = "at.spengergasse.widget.REFRESH";
    private static final String PREFS = "spengergasse_widget";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Set<Integer> HOME_STOPS = Set.of(4605, 146); // U6 Michelbeuern, 40/41 Martinstraße

    private static final int TEXT = Color.parseColor("#ECEEF1");
    private static final int MUTED = Color.parseColor("#8A929C");
    private static final int RED = Color.parseColor("#E2001A");
    private static final int AMBER = Color.parseColor("#F2A900");

    // row container, line badge, destination, delay, countdown
    private static final int[][] ROWS = {
            {R.id.dep1, R.id.dep1_line, R.id.dep1_dest, R.id.dep1_delay, R.id.dep1_min},
            {R.id.dep2, R.id.dep2_line, R.id.dep2_dest, R.id.dep2_delay, R.id.dep2_min},
            {R.id.dep3, R.id.dep3_line, R.id.dep3_dest, R.id.dep3_delay, R.id.dep3_min},
    };

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        refresh(context, goAsync());
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_REFRESH.equals(intent.getAction())) {
            RemoteViews status = new RemoteViews(context.getPackageName(), R.layout.widget_spengergasse);
            status.setTextViewText(R.id.updated, "refreshing…");
            status.setTextColor(R.id.updated, MUTED);
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            manager.partiallyUpdateAppWidget(widgetIds(context), status);
            refresh(context, goAsync());
        } else {
            super.onReceive(context, intent);
        }
    }

    private static void refresh(Context context, PendingResult pending) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            try {
                RemoteViews views = new RemoteViews(app.getPackageName(), R.layout.widget_spengergasse);
                views.setOnClickPendingIntent(R.id.widget_root, refreshIntent(app));

                SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                try {
                    String json = download(app.getString(R.string.api_url) + "/api/summary");
                    JSONObject summary = new JSONObject(json);
                    long now = System.currentTimeMillis();
                    bind(views, summary, 0);
                    prefs.edit().putString("json", json).putLong("savedAt", now).apply();
                    boolean live = summary.optBoolean("liveDataAvailable", true);
                    views.setTextViewText(R.id.updated, live ? DateFormat.format("HH:mm", now) : "WL feed down");
                    views.setTextColor(R.id.updated, live ? MUTED : AMBER);
                } catch (IOException | JSONException e) {
                    showCachedOrError(views, prefs);
                }
                AppWidgetManager.getInstance(app).updateAppWidget(widgetIds(app), views);
            } finally {
                pending.finish();
            }
        });
    }

    private static void showCachedOrError(RemoteViews views, SharedPreferences prefs) {
        String cached = prefs.getString("json", null);
        long savedAt = prefs.getLong("savedAt", 0);
        views.setTextColor(R.id.updated, RED);
        if (cached != null) {
            try {
                int minutesPassed = (int) ((System.currentTimeMillis() - savedAt) / 60_000);
                bind(views, new JSONObject(cached), minutesPassed);
                views.setTextViewText(R.id.updated, "offline · " + DateFormat.format("HH:mm", savedAt));
                return;
            } catch (JSONException ignored) {
                // fall through to the plain error state
            }
        }
        views.setTextViewText(R.id.updated, "offline");
        views.setTextViewText(R.id.route, "Server not reachable");
        views.setTextViewText(R.id.route_compare, "Free hosts sleep when idle · tap to retry");
        for (int[] row : ROWS) {
            views.setViewVisibility(row[0], View.GONE);
        }
        views.setTextViewText(R.id.worst, "");
    }

    private static void bind(RemoteViews views, JSONObject summary, int minutesPassed) throws JSONException {
        JSONObject route = summary.getJSONObject("recommendedRoute");
        Integer a = route.isNull("directU6Minutes") ? null : route.getInt("directU6Minutes");
        Integer b = route.isNull("via4041Minutes") ? null : route.getInt("via4041Minutes");

        views.setTextViewText(R.id.route, route.getString("recommended").replaceAll("\\s*\\(~\\d+ min\\)$", ""));
        String compare = "U6 " + minutes(a) + "  ·  40/41 " + minutes(b);
        if (minutesPassed == 0 && !route.isNull("leaveInMinutes")) {
            int leaveIn = route.getInt("leaveInMinutes");
            compare += "  ·  " + (leaveIn <= 0 ? "leave now" : "leave in " + leaveIn + "'");
            if (!route.isNull("arrivalTime")) {
                compare += " → " + route.getString("arrivalTime");
            }
        }
        views.setTextViewText(R.id.route_compare, compare);

        JSONArray departures = summary.getJSONArray("departures");
        int row = 0;
        for (int i = 0; i < departures.length() && row < ROWS.length; i++) {
            JSONObject d = departures.getJSONObject(i);
            int left = d.getInt("countdown") - minutesPassed;
            if (left < 0 || !HOME_STOPS.contains(d.getInt("stopId"))) {
                continue; // already gone (offline), or a transfer stop further along
            }
            int[] ids = ROWS[row++];
            String line = d.getString("line");
            int delay = d.getInt("delayMinutes");

            views.setViewVisibility(ids[0], View.VISIBLE);
            views.setTextViewText(ids[1], line);
            views.setInt(ids[1], "setBackgroundColor", lineColor(line));
            views.setTextViewText(ids[2], d.getString("towards"));
            views.setTextViewText(ids[3], delay > 0 ? "+" + delay + "m" : "");
            views.setTextColor(ids[3], delay >= 3 ? RED : AMBER);
            views.setTextViewText(ids[4], left == 0 ? "now" : left + "'");
            views.setTextColor(ids[4], left == 0 ? RED : TEXT);
        }
        for (; row < ROWS.length; row++) {
            views.setViewVisibility(ROWS[row][0], View.GONE);
        }

        views.setTextViewText(R.id.worst, "Worst this week: " + summary.getString("worstLineOfWeek"));
    }

    private static String minutes(Integer value) {
        return value == null ? "–" : value + "'";
    }

    private static int lineColor(String line) {
        switch (line) {
            case "U1": return Color.parseColor("#E3000F");
            case "U2": return Color.parseColor("#A862A4");
            case "U3": return Color.parseColor("#EF7C00");
            case "U4": return Color.parseColor("#00963F");
            case "U5": return Color.parseColor("#008F95");
            case "U6": return Color.parseColor("#9D6830");
            default:
                if (line.startsWith("N")) return Color.parseColor("#2B3A67");
                if (line.matches("\\d+[AB]")) return Color.parseColor("#1D5AA6"); // buses; tram D/O stay red
                return Color.parseColor("#C4001A");
        }
    }

    private static String download(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
        conn.setConnectTimeout(10_000);
        conn.setReadTimeout(20_000); // free-tier hosts need a moment to wake up
        conn.setRequestProperty("Accept", "application/json");
        try {
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code);
            }
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    body.append(line);
                }
            }
            return body.toString();
        } finally {
            conn.disconnect();
        }
    }

    private static PendingIntent refreshIntent(Context context) {
        Intent intent = new Intent(context, SpengergasseWidgetProvider.class).setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static int[] widgetIds(Context context) {
        return AppWidgetManager.getInstance(context)
                .getAppWidgetIds(new ComponentName(context, SpengergasseWidgetProvider.class));
    }
}
