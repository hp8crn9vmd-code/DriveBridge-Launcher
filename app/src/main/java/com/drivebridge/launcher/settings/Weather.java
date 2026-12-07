package com.drivebridge.launcher.settings;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;

import com.drivebridge.launcher.core.WeatherCodes;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Optional current-weather line from Open-Meteo (no account or key). Uses the last known
 * coarse location only; it never starts location updates. Returns null on any failure.
 */
public final class Weather {
    private Weather() {}

    public static boolean hasPermission(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Blocking. Call on a worker thread. */
    @SuppressWarnings("MissingPermission")
    public static String fetch(Context context) {
        if (!hasPermission(context)) return null;
        LocationManager manager = context.getSystemService(LocationManager.class);
        if (manager == null) return null;
        Location best = null;
        for (String provider : manager.getProviders(true)) {
            Location last;
            try { last = manager.getLastKnownLocation(provider); } catch (RuntimeException denied) { continue; }
            if (last != null && (best == null || last.getTime() > best.getTime())) best = last;
        }
        if (best == null) return null;
        HttpURLConnection connection = null;
        try {
            URL url = new URL(String.format(Locale.ROOT,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,weather_code",
                    best.getLatitude(), best.getLongitude()));
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            if (connection.getResponseCode() != 200) return null;
            JSONObject current = new JSONObject(read(connection.getInputStream())).getJSONObject("current");
            return WeatherCodes.line(current.getDouble("temperature_2m"), current.optInt("weather_code", -1));
        } catch (Exception failed) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String read(InputStream in) throws java.io.IOException {
        try (InputStream stream = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0;
            for (int n; (n = stream.read(buffer)) > 0; ) {
                total += n;
                if (total > 64 * 1024) throw new java.io.IOException("Response too large");
                out.write(buffer, 0, n);
            }
            return out.toString("UTF-8");
        }
    }
}
