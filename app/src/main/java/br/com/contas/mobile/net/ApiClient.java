package br.com.contas.mobile.net;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class ApiClient {
    private final String base, token, space;
    public ApiClient(String base, String token, String space) {
        this.base = base;
        this.token = token;
        this.space = space == null ? "" : space;
    }
    public ApiClient withSpace(String value) { return new ApiClient(base, token, value); }
    public String base() { return base; }
    public String token() { return token; }
    public String space() { return space; }

    public static final class Failure extends IOException {
        public final int status;
        Failure(int status, String message) { super(message); this.status = status; }
    }
    public static String encode(String value) {
        try { return URLEncoder.encode(value, "UTF-8").replace("+", "%20"); }
        catch (UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }

    private HttpURLConnection open(String path, String method) throws IOException {
        if (!path.startsWith("/") || path.startsWith("//") || path.contains("\r") || path.contains("\n"))
            throw new IOException("Rota inválida.");
        HttpURLConnection c = (HttpURLConnection) new URL(base + "/api" + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(45000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("Authorization", "Bearer " + token);
        if (!space.isEmpty()) c.setRequestProperty("X-Contas-Space", space);
        return c;
    }
    private static byte[] read(InputStream in, int limit) throws IOException {
        if (in == null) return new byte[0];
        try (InputStream input = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192]; int n;
            while ((n = input.read(buf)) != -1) {
                if (out.size() + n > limit) throw new IOException("Resposta muito grande.");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }
    private static void check(HttpURLConnection c) throws IOException {
        int status = c.getResponseCode();
        if (status >= 200 && status < 300) return;
        String body = new String(read(c.getErrorStream(), 65536), StandardCharsets.UTF_8);
        String message = "Erro HTTP " + status + ".";
        try {
            JSONObject j = new JSONObject(body);
            message = j.optString("message", message);
            JSONArray fields = j.optJSONArray("fields");
            if (fields != null) for (int i = 0; i < fields.length(); i++) message += "\n" + fields.optString(i);
        } catch (JSONException ignored) {}
        if (status == 401) message = "Token inválido ou expirado.";
        if (status == 403) message = "Acesso ao espaço negado.";
        if (status >= 300 && status < 400) message = "O servidor redirecionou a conexão. Confira a URL.";
        throw new Failure(status, message);
    }
    public Object request(String method, String path, JSONObject body) throws Exception {
        HttpURLConnection c = open(path, method);
        try {
            if (body != null) {
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                c.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = c.getOutputStream()) { out.write(bytes); }
            }
            check(c);
            byte[] bytes = read(c.getInputStream(), 32 * 1024 * 1024);
            if (bytes.length == 0) return null;
            String json = new String(bytes, StandardCharsets.UTF_8).trim();
            if (json.startsWith("[")) return new JSONArray(json);
            return new JSONObject(json);
        } finally { c.disconnect(); }
    }
    public JSONObject getObject(String path) throws Exception {
        Object o = request("GET", path, null);
        if (!(o instanceof JSONObject)) throw new IOException("Resposta inesperada.");
        return (JSONObject) o;
    }
    public JSONArray getArray(String path) throws Exception {
        Object o = request("GET", path, null);
        if (!(o instanceof JSONArray)) throw new IOException("Resposta inesperada.");
        return (JSONArray) o;
    }
    public void upload(long entryId, String filename, String mediaType, byte[] bytes) throws Exception {
        if (bytes.length == 0 || bytes.length > 5 * 1024 * 1024)
            throw new IOException("O arquivo deve ter até 5 MB.");
        String boundary = "Contas" + java.util.UUID.randomUUID().toString();
        String safe = filename == null ? "arquivo" : filename.replaceAll("[^a-zA-Z0-9._-]", "_");
        String type = mediaType != null && mediaType.matches("[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+-]+")
                ? mediaType : "application/octet-stream";
        byte[] head = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" +
                safe + "\"\r\nContent-Type: " + type + "\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] tail = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        HttpURLConnection c = open("/entries/" + entryId + "/attachments", "POST");
        try {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            c.setFixedLengthStreamingMode(head.length + bytes.length + tail.length);
            try (OutputStream out = c.getOutputStream()) { out.write(head); out.write(bytes); out.write(tail); }
            check(c);
        } finally { c.disconnect(); }
    }
    public void download(String path, OutputStream output) throws Exception {
        HttpURLConnection c = open(path, "GET");
        try {
            check(c);
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[16384]; int n;
                while ((n = in.read(buf)) != -1) output.write(buf, 0, n);
                output.flush();
            }
        } finally { c.disconnect(); }
    }
}
