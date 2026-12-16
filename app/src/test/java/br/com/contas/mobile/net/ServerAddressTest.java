package br.com.contas.mobile.net;

import org.junit.Test;
import static org.junit.Assert.*;

public class ServerAddressTest {
    @Test public void normalizesHttpsAndDebugHttp() {
        assertEquals("https://example.org/prefix", ServerAddress.normalize(" https://example.org/prefix/ ", false));
        assertEquals("http://10.0.2.2:8080", ServerAddress.normalize("http://10.0.2.2:8080/", true));
    }
    @Test public void rejectsUnsafeAddresses() {
        for (String url : new String[]{"http://example.org", "https://user@example.org",
                "https://example.org?token=x", "https://example.org/#x", "https://example.org/../api", "file:///tmp/a", ""}) {
            try { ServerAddress.normalize(url, false); fail(url); } catch (IllegalArgumentException expected) {}
        }
    }
}
