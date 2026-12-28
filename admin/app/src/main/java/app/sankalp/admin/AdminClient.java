package app.sankalp.admin;

import android.content.res.AssetManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;
import static java.nio.charset.StandardCharsets.UTF_8;

final class AdminClient {
    private static final String QUERY = "SELECT sankalp.mobile_manage($1::jsonb)::text AS result";
    private final AssetManager assets;

    AdminClient(AssetManager assets) {
        this.assets = assets;
    }

    String reply(String message) {
        JSONObject reply = new JSONObject();
        try {
            JSONObject input = new JSONObject(message);
            reply.put("id", input.getInt("id"));
            String credential = input.getString("credential");
            JSONObject request = input.getJSONObject("request");
            if (!credential.matches("[0-9a-f]{64}") ||
                    !request.getString("action").matches("list|open|edit|remove|password|configure")) {
                return failure(reply, "Invalid Admin request. Sign in again.");
            }
            return reply.put("result", execute(credential, request)).toString();
        } catch (UnknownHostException e) {
            return failure(reply, "Android couldn’t find Neon. Check internet access and Private DNS.");
        } catch (SocketTimeoutException e) {
            return failure(reply, "Neon took too long to respond. Check your connection and refresh before retrying.");
        } catch (SSLException e) {
            return failure(reply, "Secure connection failed. Check your phone’s date, time and network.");
        } catch (IOException e) {
            return failure(reply, "Connection interrupted. Check Wi-Fi or mobile data and refresh before retrying.");
        } catch (JSONException e) {
            return failure(reply, "Unexpected Admin response. Reopen the app and try again.");
        }
    }

    private JSONObject execute(String credential, JSONObject request) throws IOException, JSONException {
        JSONObject target = new JSONObject(read(assets.open("neon.json")));
        String host = target.getString("host");
        String database = target.getString("path");
        URL endpoint = new URL("https://api." + host.substring(host.indexOf('.') + 1) + "/sql");
        HttpsURLConnection connection = (HttpsURLConnection) endpoint.openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(25000);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Neon-Connection-String",
                    "postgresql://sankalp_admin_app:" + credential + "@" + host + database + "?sslmode=require");
            byte[] body = new JSONObject().put("query", QUERY)
                    .put("params", new JSONArray().put(request.toString())).toString().getBytes(UTF_8);
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            try (java.io.OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }
            int status = connection.getResponseCode();
            if (status != 200) {
                InputStream stream = connection.getErrorStream();
                String error = stream == null ? "" : read(stream);
                if (error.contains("password authentication failed") || error.contains("28P01")) {
                    return new JSONObject().put("error", "Incorrect Admin password. Try again.");
                }
                String reason = status == 429 ? "Too many requests. Wait a minute and try again."
                        : "Neon returned HTTP " + status + ". Refresh before retrying.";
                return new JSONObject().put("error", reason);
            }
            String result = new JSONObject(read(connection.getInputStream()))
                    .getJSONArray("rows").getJSONObject(0).getString("result");
            return new JSONObject(result).put("host", host);
        } finally {
            connection.disconnect();
        }
    }

    private static String read(InputStream stream) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, UTF_8))) {
            StringBuilder content = new StringBuilder();
            char[] buffer = new char[8192];
            int count;
            while ((count = reader.read(buffer)) != -1) content.append(buffer, 0, count);
            return content.toString();
        }
    }

    private static String failure(JSONObject reply, String message) {
        try {
            return reply.put("result", new JSONObject().put("error", message)).toString();
        } catch (JSONException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
