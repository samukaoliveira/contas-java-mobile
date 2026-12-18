package br.com.contas.mobile;

import org.junit.Test;
import static br.com.contas.mobile.SnfinRoutes.*;
import static org.junit.Assert.*;

public class SnfinRoutesTest {
    private static final String ORIGIN = "https://contas.example";
    private String resolve(String url, String method, boolean mainFrame) {
        return SnfinRoutes.resolve(ORIGIN, url, method, mainFrame);
    }
    @Test public void validatesServerOrigins() {
        assertEquals(ORIGIN, origin(" HTTPS://CONTAS.example:443/ ", false));
        assertEquals("http://10.0.2.2:8080", origin("http://10.0.2.2:8080/", true));
        for (String url : new String[]{"http://contas.example", "https://user@contas.example",
                "https://contas.example/api", "https://contas.example?x=1",
                "https://contas.example#x", "https://contas.example:65536", "file:///tmp"}) {
            try { origin(url, false); fail(url); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void servesPackagedDocumentsAndAssets() {
        assertEquals(DOCUMENT, resolve(ORIGIN + "/", "GET", true));
        assertEquals(DOCUMENT, resolve(ORIGIN + "/login?returnUrl=%2F", "GET", true));
        assertEquals("web/main-ab.js", resolve(ORIGIN + "/main-ab.js", "GET", false));
        assertEquals("android.css", resolve(ORIGIN + "/android.css", "GET", false));
    }
    @Test public void onlyApiGoesToNetwork() {
        assertEquals(API, resolve(ORIGIN + "/api/entries?search=cart%C3%A3o", "GET", false));
        assertEquals(API, resolve(ORIGIN + "/api/auth/login", "POST", false));
        assertEquals(API, resolve(ORIGIN + "/api/attachments/123", "DELETE", false));
        assertNull(resolve(ORIGIN + "/api/attachments/123", "GET", true));
        assertNull(resolve(ORIGIN + "/login", "GET", false));
        assertNull(resolve(ORIGIN + "/not-an-asset", "GET", false));
    }
    @Test public void rejectsOtherOriginsAndTraversal() {
        for (String url : new String[]{"file:///etc", "content://a/1", "javascript:alert(1)",
                ORIGIN + ".example/api/foo", ORIGIN + "@example.org/api/foo", ORIGIN + "/api/../x",
                ORIGIN + "/api/%2e%2e/x", ORIGIN.replace("https:", "http:") + "/api/me"}) {
            assertNull(resolve(url, "GET", false));
            assertNull(resolve(url, "GET", true));
        }
    }
    @Test public void normalizesNames() {
        assertEquals("comprovante", fileName("../arquivo"));
        assertEquals("nota_2026.pdf", fileName("nota/2026.pdf"));
    }
}
