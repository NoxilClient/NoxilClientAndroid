package git.artdeell.mojo.noxil;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class NoxilApi {
    public static final String BASE = "https://minecraft-backend-feej.onrender.com";
    private static final String PREFS = "noxil_account";

    private NoxilApi() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // Shared preferences can be unavailable for a short moment at boot (for
    // example before the user unlocks the phone). Never let that crash the app.
    private static String readString(Context context, String key, String fallback) {
        try {
            String value = prefs(context).getString(key, fallback);
            return value == null ? fallback : value;
        } catch (Throwable e) {
            return fallback;
        }
    }

    public static String getUuid(Context context) {
        return readString(context, "uuid", "");
    }

    public static String getUsername(Context context) {
        return readString(context, "username", "");
    }

    public static boolean isSignedIn(Context context) {
        return !getUuid(context).isEmpty();
    }

    public static int getCoins(Context context) {
        try {
            return prefs(context).getInt("coins", 0);
        } catch (Throwable e) {
            return 0;
        }
    }

    public static void saveAccount(Context context, String uuid, String username, String skinUrl) {
        try {
            prefs(context).edit()
                    .putString("uuid", uuid == null ? "" : uuid.toLowerCase())
                    .putString("username", username == null ? "Player" : username)
                    .putString("skinUrl", skinUrl == null ? "" : skinUrl)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    public static void saveCoins(Context context, int coins) {
        try {
            prefs(context).edit().putInt("coins", coins).apply();
        } catch (Throwable ignored) {
        }
    }

    public static void clearAccount(Context context) {
        try {
            prefs(context).edit().clear().apply();
        } catch (Throwable ignored) {
        }
    }

    private static JSONObject request(String path, String method, JSONObject body) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(BASE + path).openConnection();
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(25000);
        conn.setRequestMethod(method);
        conn.setRequestProperty("Accept", "application/json");
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            try (OutputStream out = conn.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = conn.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        String text = "";
        if (stream != null) {
            try (InputStream in = stream) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int read;
                while ((read = in.read(chunk)) > 0) {
                    buffer.write(chunk, 0, read);
                }
                text = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            }
        }
        conn.disconnect();
        if (text.isEmpty()) {
            throw new IOException("HTTP " + code);
        }
        try {
            return new JSONObject(text);
        } catch (Exception e) {
            throw new IOException("HTTP " + code + ": invalid response");
        }
    }

    private static JSONObject post(String path, JSONObject body) throws IOException {
        return request(path, "POST", body);
    }

    private static JSONObject get(String path) throws IOException {
        return request(path, "GET", null);
    }

    public static JSONObject startDeviceLogin() throws IOException {
        return post("/auth/device/start", new JSONObject());
    }

    public static JSONObject pollDeviceLogin(String deviceCode) throws IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("deviceCode", deviceCode);
        } catch (Exception e) {
            throw new IOException("Invalid request");
        }
        return post("/auth/device/poll", body);
    }

    public static void rememberUser(String uuid, String username) {
        try {
            JSONObject body = new JSONObject();
            body.put("uuid", uuid);
            body.put("username", username);
            post("/market/user", body);
        } catch (Exception ignored) {
        }
    }

    public static JSONObject fetchState(String uuid) throws IOException {
        return get("/market/state/" + uuid);
    }

    public static JSONObject buyCape(String uuid, int capeId) throws IOException {
        try {
            JSONObject body = new JSONObject();
            body.put("uuid", uuid);
            body.put("capeId", capeId);
            return post("/market/buy", body);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Invalid request");
        }
    }

    public static JSONObject equipCape(String uuid, int capeId) throws IOException {
        try {
            JSONObject body = new JSONObject();
            body.put("uuid", uuid);
            body.put("capeId", capeId);
            return post("/market/equip", body);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Invalid request");
        }
    }
}
