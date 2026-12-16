package br.com.contas.mobile.net;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public class ApiClientTest {
    private ServerSocket server;
    private Thread worker;
    private ApiClient client;
    private final AtomicReference<String> received=new AtomicReference<>();
    @Before public void start() throws Exception {
        server=new ServerSocket(0,10,InetAddress.getByName("127.0.0.1"));
        worker=new Thread(() -> {
            while(!server.isClosed()) {
                try(Socket socket=server.accept()) {
                    BufferedReader in=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.US_ASCII));
                    String first=in.readLine(), line, auth=null, space=null;
                    while((line=in.readLine())!=null && !line.isEmpty()) {
                        if(line.startsWith("Authorization: ")) auth=line.substring(15);
                        if(line.startsWith("X-Contas-Space: ")) space=line.substring(16);
                    }
                    String path=first.split(" ")[1], status, body;
                    if(path.equals("/api/me")) {
                        received.set(auth+"|"+space); status="200 OK"; body="{\"user\":\"teste\",\"space\":\"local\"}";
                    } else if(path.equals("/api/redirect")) {
                        status="302 Found"; body="";
                    } else { status="401 Unauthorized"; body=""; }
                    byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
                    OutputStream out=socket.getOutputStream();
                    out.write(("HTTP/1.1 "+status+"\r\nContent-Length: "+bytes.length+
                            "\r\nLocation: /api/me\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    out.write(bytes); out.flush();
                } catch(IOException ignored) {}
            }
        });
        worker.setDaemon(true); worker.start();
        client=new ApiClient("http://127.0.0.1:"+server.getLocalPort(),"secret","local");
    }
    @After public void stop() throws Exception { if(server!=null) server.close(); if(worker!=null) worker.join(1000); }
    @Test public void sendsAuthenticationAndSpace() throws Exception {
        assertEquals("teste",client.getObject("/me").getString("user"));
        assertEquals("Bearer secret|local",received.get());
    }
    @Test public void refusesRedirectsAndReportsUnauthorized() throws Exception {
        for(String path:new String[]{"/redirect","/denied"}) {
            try { client.getObject(path); fail(path); }
            catch(ApiClient.Failure e) { assertEquals(path.equals("/redirect")?302:401,e.status); }
        }
        assertNull(received.get());
    }
}
