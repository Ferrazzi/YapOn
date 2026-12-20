package com.ferra.directchat;
import android.graphics.*;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class OsmHelper {
    static final String CREDIT = "\u00a9 OpenStreetMap contributors";
    private static final String TILE_URL = "https://tile.openstreetmap.org/%d/%d/%d.png";
    private static final String NOMINATIM_URL = "https://nominatim.openstreetmap.org/reverse?lat=%f&lon=%f&format=json&zoom=16&addressdetails=1&accept-language=it";
    private static final int ZOOM = 15;
    private static final int W = LocationPacket.WIDTH, H = LocationPacket.HEIGHT;

    static byte[] fetchMapImage(double lat, double lon) {
        try {
            double n = 1 << ZOOM;
            double tileXd = (lon + 180.0) / 360.0 * n;
            double latRad = Math.toRadians(lat);
            double tileYd = (1.0 - Math.log(Math.tan(latRad) + 1.0 / Math.cos(latRad)) / Math.PI) / 2.0 * n;
            double left = tileXd * 256 - W / 2.0;
            double top = tileYd * 256 - H / 2.0;
            int minX = (int) Math.floor(left / 256);
            int maxX = (int) Math.floor((left + W - 1) / 256);
            int minY = (int) Math.floor(top / 256);
            int maxY = (int) Math.floor((top + H - 1) / 256);
            Bitmap result = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            boolean ok = false;
            try {
                Canvas c = new Canvas(result);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                for (int y = minY; y <= maxY; y++) {
                    for (int x = minX; x <= maxX; x++) {
                        int tileY = Math.max(0, Math.min(y, (1 << ZOOM) - 1));
                        int tileX = Math.floorMod(x, 1 << ZOOM);
                        Bitmap tile = downloadTile(ZOOM, tileX, tileY);
                        if (tile == null) return new byte[0];
                        try {
                            float dl = (float) (x * 256.0 - left);
                            float dt = (float) (y * 256.0 - top);
                            c.drawBitmap(tile, null, new RectF(dl, dt, dl + 256, dt + 256), p);
                        } finally { tile.recycle(); }
                    }
                }
                drawPin(c, W / 2f, H / 2f);
                ok = true;
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                if (result.compress(Bitmap.CompressFormat.JPEG, 85, out) && out.size() <= LocationPacket.MAX_IMAGE)
                    return out.toByteArray();
                return new byte[0];
            } finally { if (!ok || result != null) result.recycle(); }
        } catch (Exception | OutOfMemoryError e) { return new byte[0]; }
    }

    private static void drawPin(Canvas c, float cx, float cy) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        Path pin = new Path();
        float r = 12, h = 18;
        pin.addCircle(cx, cy - h, r, Path.Direction.CW);
        pin.moveTo(cx - r * 0.55f, cy - h + r * 0.7f);
        pin.lineTo(cx, cy);
        pin.lineTo(cx + r * 0.55f, cy - h + r * 0.7f);
        pin.close();
        p.setColor(0xFFE53935);
        c.drawPath(pin, p);
        p.setColor(0xFFB71C1C);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        c.drawPath(pin, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        c.drawCircle(cx, cy - h, 5, p);
    }

    private static Bitmap downloadTile(int z, int x, int y) {
        try {
            URL url = new URL(String.format(Locale.ROOT, TILE_URL, z, x, y));
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestProperty("User-Agent", "YapOn/1.0");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            try {
                if (conn.getResponseCode() != 200) return null;
                try (InputStream in = conn.getInputStream()) {
                    byte[] data = readAll(in, 1048576);
                    return BitmapFactory.decodeByteArray(data, 0, data.length);
                }
            } finally { conn.disconnect(); }
        } catch (Exception e) { return null; }
    }

    static String reverseGeocode(double lat, double lon) {
        try {
            URL url = new URL(String.format(Locale.ROOT, NOMINATIM_URL, lat, lon));
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestProperty("User-Agent", "YapOn/1.0");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            try {
                if (conn.getResponseCode() != 200) return "";
                try (InputStream in = conn.getInputStream()) {
                    String json = new String(readAll(in, 65536), StandardCharsets.UTF_8);
                    JSONObject obj = new JSONObject(json);
                    if (obj.has("address")) {
                        JSONObject addr = obj.getJSONObject("address");
                        String road = addr.optString("road", "");
                        String house = addr.optString("house_number", "");
                        String city = addr.optString("city", addr.optString("town", addr.optString("village", addr.optString("municipality", ""))));
                        String country = addr.optString("country", "");
                        StringBuilder sb = new StringBuilder();
                        if (!road.isEmpty()) {
                            sb.append(road);
                            if (!house.isEmpty()) sb.append(", ").append(house);
                        }
                        if (!city.isEmpty()) {
                            if (sb.length() > 0) sb.append(", ");
                            sb.append(city);
                        }
                        if (!country.isEmpty()) {
                            if (sb.length() > 0) sb.append(", ");
                            sb.append(country);
                        }
                        String result = sb.toString().trim();
                        return result.length() > 240 ? result.substring(0, 240) : result;
                    }
                    return obj.optString("display_name", "").length() > 240 ? obj.optString("display_name", "").substring(0, 240) : obj.optString("display_name", "");
                }
            } finally { conn.disconnect(); }
        } catch (Exception e) { return ""; }
    }

    private static byte[] readAll(InputStream in, int max) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n, total = 0;
        while ((n = in.read(b)) != -1) {
            total += n;
            if (total > max) throw new IOException("too large");
            buf.write(b, 0, n);
        }
        return buf.toByteArray();
    }
}
