package br.com.contas.mobile;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.view.WindowInsets;
import android.webkit.*;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SnfinActivity extends Activity {
    private static final int PICK = 1, SAVE = 2;
    private static final int LIMIT = 5 * 1024 * 1024;
    private final ExecutorService files = Executors.newSingleThreadExecutor();
    private WebView web;
    private WebMessagePort channel;
    private ValueCallback<Uri[]> picker;
    private byte[] pending;
    private boolean waiting;
    private volatile String origin;
    private AlertDialog serverDialog;

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout frame = new FrameLayout(this);
        if (Build.VERSION.SDK_INT >= 30) {
            frame.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return WindowInsets.CONSUMED;
            });
            getWindow().setDecorFitsSystemWindows(false);
        }
        web = new WebView(this);
        web.setBackgroundColor(0xfff4f6f5);
        frame.addView(web);
        setContentView(frame);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
        web.setWebViewClient(new LocalClient());
        web.setWebChromeClient(new Documents());
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        }
        String saved = getSharedPreferences("server", MODE_PRIVATE).getString("origin", null);
        if (saved != null) {
            try { loadServer(SnfinRoutes.origin(saved, BuildConfig.DEBUG)); }
            catch (IllegalArgumentException ignored) { origin = null; }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (origin == null && (serverDialog == null || !serverDialog.isShowing())) chooseServer();
    }

    private void loadServer(String address) {
        if (channel != null) { channel.close(); channel = null; }
        web.stopLoading();
        origin = address;
        getSharedPreferences("server", MODE_PRIVATE).edit().putString("origin", address).apply();
        web.clearHistory();
        web.loadUrl(address + "/");
    }

    private void chooseServer() {
        if (serverDialog != null && serverDialog.isShowing()) return;
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://servidor.exemplo");
        input.setText(origin == null ? "" : origin);
        input.setSelectAllOnFocus(true);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("Servidor Contas")
                .setMessage(BuildConfig.DEBUG ? "Informe a origem do servidor HTTPS ou HTTP de teste."
                        : "Informe a origem HTTPS do servidor.")
                .setView(input)
                .setPositiveButton("Conectar", null)
                .setNeutralButton("Acesso por token", (dialog, which) ->
                        startActivity(new Intent(this, MainActivity.class)));
        if (origin == null) builder.setCancelable(false);
        else builder.setNegativeButton("Cancelar", null);
        serverDialog = builder.create();
        serverDialog.setOnShowListener(dialog -> serverDialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    try {
                        String address = SnfinRoutes.origin(input.getText().toString(), BuildConfig.DEBUG);
                        serverDialog.dismiss();
                        loadServer(address);
                    } catch (IllegalArgumentException e) { input.setError(e.getMessage()); }
                }));
        serverDialog.show();
    }

    private class LocalClient extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return !SnfinRoutes.DOCUMENT.equals(SnfinRoutes.resolve(origin, request.getUrl().toString(),
                    request.getMethod(), request.isForMainFrame()));
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            String path = SnfinRoutes.resolve(origin, request.getUrl().toString(), request.getMethod(), request.isForMainFrame());
            if (SnfinRoutes.API.equals(path)) return null; // cookies, CSRF e corpo tratados pelo Angular
            if (path != null) {
                try {
                    InputStream in = getAssets().open(path);
                    String mime = path.endsWith(".js") ? "application/javascript" : path.endsWith(".css")
                            ? "text/css" : path.endsWith(".png") ? "image/png" : "text/html";
                    WebResourceResponse response = new WebResourceResponse(mime,
                            path.endsWith(".png") ? null : "UTF-8", in);
                    if (SnfinRoutes.DOCUMENT.equals(path)) {
                        response.setResponseHeaders(Collections.singletonMap("Content-Security-Policy",
                                "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                                + "img-src 'self'; connect-src 'self' blob:; base-uri 'self'; form-action 'none'"));
                    }
                    return response;
                } catch (IOException ignored) { /* recurso ausente, sem fallback remoto */ }
            }
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null);
        }

        @Override public void onPageFinished(WebView view, String url) {
            String current = origin;
            if (!SnfinRoutes.DOCUMENT.equals(SnfinRoutes.resolve(current, url, "GET", true))) return;
            if (channel != null) channel.close();
            WebMessagePort[] pair = view.createWebMessageChannel();
            channel = pair[0];
            channel.setWebMessageCallback(new WebMessagePort.WebMessageCallback() {
                @Override public void onMessage(WebMessagePort port, WebMessage message) {
                    if (port == channel && !isDestroyed()) receive(message.getData());
                }
            });
            view.postWebMessage(new WebMessage("snfin", new WebMessagePort[]{pair[1]}),
                    Uri.parse(current));
        }

        @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            recreate();
            return true;
        }
    }

    private class Documents extends WebChromeClient {
        @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                                   FileChooserParams params) {
            if (picker != null) picker.onReceiveValue(null);
            picker = callback;
            try {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK);
            } catch (ActivityNotFoundException e) {
                picker = null;
                callback.onReceiveValue(null);
                toast("Não há seletor de arquivos disponível.");
            }
            return true;
        }
    }

    private void receive(String data) {
        if (data == null || data.length() > 7000000) return;
        if ("server".equals(data)) { chooseServer(); return; }
        if ("token".equals(data)) {
            startActivity(new Intent(this, MainActivity.class));
            return;
        }
        if (pending != null || waiting) return;
        try {
            JSONObject doc = new JSONObject(data);
            String name = SnfinRoutes.fileName(doc.getString("name"));
            String mime = doc.optString("mime", "");
            String type = mime.matches("[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+-]+") ? mime : "application/octet-stream";
            String body = doc.getString("body");
            waiting = true;
            files.execute(() -> {
                byte[] bytes;
                try { bytes = Base64.decode(body, Base64.NO_WRAP); }
                catch (IllegalArgumentException e) { bytes = null; }
                byte[] result = bytes;
                runOnUiThread(() -> chooseDestination(result, name, type));
            });
        } catch (JSONException e) {
            toast("Não foi possível abrir o comprovante.");
        }
    }

    private void chooseDestination(byte[] bytes, String name, String type) {
        waiting = false;
        if (isDestroyed() || isFinishing()) return;
        if (bytes == null || bytes.length > LIMIT) {
            toast("Comprovante inválido ou maior que 5 MB.");
            return;
        }
        pending = bytes;
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_TITLE, name), SAVE);
        } catch (ActivityNotFoundException e) {
            pending = null;
            toast("Não há seletor de arquivos disponível.");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        boolean valid = uri != null && "content".equals(uri.getScheme())
                && !(getPackageName() + ".updates").equals(uri.getAuthority());
        if (request == PICK && picker != null) {
            picker.onReceiveValue(valid ? new Uri[]{uri} : null);
            picker = null;
        } else if (request == SAVE) {
            byte[] bytes = pending;
            pending = null;
            if (!valid) return;
            if (bytes == null) { toast("Selecione o comprovante novamente."); return; }
            files.execute(() -> {
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IOException();
                    out.write(bytes);
                } catch (IOException | RuntimeException e) {
                    runOnUiThread(() -> toast("Não foi possível salvar o arquivo."));
                    return;
                }
                runOnUiThread(() -> toast("Comprovante salvo."));
            });
        }
    }

    private void toast(String text) {
        Toast.makeText(getApplicationContext(), text, Toast.LENGTH_SHORT).show();
    }

    private void back() {
        web.evaluateJavascript("window.snfinBack && window.snfinBack()", handled -> {
            if (!"true".equals(handled)) moveTaskToBack(true);
        });
    }

    @Override public void onBackPressed() { back(); }

    @Override protected void onDestroy() {
        if (picker != null) picker.onReceiveValue(null);
        if (channel != null) channel.close();
        files.shutdown();
        ((FrameLayout) web.getParent()).removeView(web);
        web.destroy();
        super.onDestroy();
    }
}
