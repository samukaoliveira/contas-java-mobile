package br.com.contas.mobile;

import java.net.URI;
import java.util.Locale;

/** Somente chamadas de dados saem do APK. Nunca carrega páginas remotas. */
final class SnfinRoutes {
    static final String API = "@api";
    static final String DOCUMENT = "android.html";

    private SnfinRoutes() {}

    static String origin(String input, boolean allowHttp) {
        try {
            URI uri = URI.create(input == null ? "" : input.trim());
            String path = uri.getRawPath();
            if (uri.getRawQuery() != null || uri.getRawFragment() != null ||
                    !(path == null || path.isEmpty() || path.equals("/"))) throw new IllegalArgumentException();
            String result = originOf(uri, allowHttp);
            if (result == null) throw new IllegalArgumentException();
            return result;
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(allowHttp
                    ? "Informe a origem HTTP ou HTTPS, sem caminho."
                    : "Informe a origem HTTPS, sem caminho.");
        }
    }

    private static String originOf(URI uri, boolean allowHttp) {
        String scheme = uri.getScheme();
        if (scheme == null || uri.getHost() == null || uri.getRawUserInfo() != null) return null;
        scheme = scheme.toLowerCase(Locale.ROOT);
        if (!scheme.equals("https") && !(allowHttp && scheme.equals("http"))) return null;
        int port = uri.getPort();
        if (port == 0 || port > 65535 || uri.getRawAuthority().endsWith(":")) return null;
        if ((scheme.equals("https") && port == 443) || (scheme.equals("http") && port == 80)) port = -1;
        return scheme + "://" + uri.getHost().toLowerCase(Locale.ROOT) + (port == -1 ? "" : ":" + port);
    }

    static String resolve(String origin, String url, String method, boolean mainFrame) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (origin == null || !origin.equals(originOf(uri, true))) return null;
        String path = uri.getRawPath();
        if (path == null || path.contains("..") || path.contains("%") || path.contains("//")) return null;
        if (mainFrame) {
            return "GET".equals(method) && (path.equals("/") || path.equals("/login")) ? DOCUMENT : null;
        }
        if (path.startsWith("/api/")) return API;
        if (!"GET".equals(method)) return null;
        if (path.equals("/android.js") || path.equals("/android.css")) return path.substring(1);
        if (path.matches("/[A-Za-z0-9_-]+[.](js|css|png)")) return "web" + path;
        return null;
    }

    static String fileName(String name) {
        String clean = name.replaceAll("[\\p{Cntrl}\\p{Cf}/\\\\:*?\"<>|]", "_").trim();
        if (clean.isEmpty() || clean.startsWith(".")) return "comprovante";
        return clean.substring(0, Math.min(clean.length(), 150));
    }
}
