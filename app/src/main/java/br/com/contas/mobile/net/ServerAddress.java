package br.com.contas.mobile.net;

import java.net.URI;

public final class ServerAddress {
    private ServerAddress() {}
    public static String normalize(String input, boolean allowHttp) {
        try {
            URI uri = new URI(input == null ? "" : input.trim());
            String scheme = uri.getScheme();
            if (uri.getHost() == null || uri.getRawUserInfo() != null ||
                    uri.getRawQuery() != null || uri.getRawFragment() != null ||
                    !("https".equalsIgnoreCase(scheme) || allowHttp && "http".equalsIgnoreCase(scheme)))
                throw new IllegalArgumentException();
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            while (path.endsWith("/")) path = path.substring(0, path.length() - 1);
            if (path.contains("..") || path.contains("%")) throw new IllegalArgumentException();
            return scheme.toLowerCase(java.util.Locale.ROOT) + "://" + uri.getRawAuthority() + path;
        } catch (Exception e) {
            throw new IllegalArgumentException(allowHttp
                    ? "Informe uma URL HTTP ou HTTPS válida."
                    : "Informe uma URL HTTPS válida.");
        }
    }
}
