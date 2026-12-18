package br.com.contas.mobile;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import br.com.contas.mobile.update.UpdateInstaller;
import br.com.contas.mobile.update.UpdateProvider;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import br.com.contas.mobile.net.ApiClient;
import br.com.contas.mobile.net.ServerAddress;
import br.com.contas.mobile.security.SecureSession;
import br.com.contas.mobile.ui.*;
import br.com.contas.mobile.util.Json;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class MainActivity extends Activity {
    public final Ui ui = new Ui(this);
    public final ExecutorService io = Executors.newSingleThreadExecutor();
    public ApiClient api;
    public JSONArray accounts = new JSONArray(), cards = new JSONArray(), categories = new JSONArray();
    public JSONObject identity = new JSONObject();
    public LinearLayout body;
    public Pages pages;
    public Editors editors;
    public String page = "home";
    private SecureSession secure;
    private boolean remember;
    private FrameLayout frame, overlay;
    private LinearLayout shell;
    private ScrollView scroll;
    private int pending;
    private Long uploadEntry;
    private String downloadPath;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        secure = new SecureSession(this);
        pages = new Pages(this); editors = new Editors(this);
        ApiClient saved = secure.load();
        login(saved);
        if (saved != null) connect(saved.base(), saved.token(), saved.space(), true);
    }
    @Override protected void onDestroy() { io.shutdownNow(); super.onDestroy(); }

    private void mount(View content) {
        frame = new FrameLayout(this); frame.setBackgroundColor(Ui.BG);
        if (Build.VERSION.SDK_INT >= 35) {
            frame.setOnApplyWindowInsetsListener((v, insets) -> {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
                return insets;
            });
        }
        frame.addView(content, new FrameLayout.LayoutParams(-1, -1));
        overlay = new FrameLayout(this); overlay.setBackgroundColor(0x330e2934);
        overlay.setClickable(true); overlay.setFocusable(true);
        ProgressBar p = new ProgressBar(this);
        overlay.addView(p, new FrameLayout.LayoutParams(ui.dp(48), ui.dp(48), Gravity.CENTER));
        overlay.setVisibility(pending > 0 ? View.VISIBLE : View.GONE);
        frame.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);
    }
    private void login(ApiClient saved) {
        LinearLayout root = ui.column(); root.setGravity(Gravity.CENTER);
        ScrollView sv = new ScrollView(this); sv.setFillViewport(true); sv.addView(root); ui.pad(root, 24);
        ui.add(root, ui.text("CONTAS", 14, Ui.TEAL, true)); ui.gap(root, 8);
        ui.add(root, ui.title("Seu controle financeiro"));
        ui.add(root, ui.subtitle("Conecte-se ao servidor Contas Java."));
        ui.gap(root, 20);
        Ui.Form form = ui.form().text("url", "Endereço HTTPS do servidor", saved == null ? "" : saved.base())
                .password("token", "Token de acesso").check("remember", "Lembrar neste dispositivo", saved != null);
        if (saved != null) form.inputView("token").setText(saved.token());
        if (BuildConfig.DEBUG) {
            form.inputView("url").setHint("http://10.0.2.2:8080");
            ui.add(root, ui.subtitle("Na versão de teste, HTTP transmite o token sem criptografia."));
        } else form.inputView("url").setHint("https://servidor.exemplo");
        ui.add(root, form.view); ui.gap(root, 12);
        ui.add(root, ui.button("Conectar", true, () -> {
            try {
                String base = ServerAddress.normalize(form.required("url"), BuildConfig.DEBUG);
                String token = form.required("token");
                if (token.contains("\n") || token.contains("\r")) throw new IllegalArgumentException("Token inválido.");
                connect(base, token, "", form.checked("remember"));
            } catch (RuntimeException e) { error(e); }
        }));
        ui.add(root, ui.button("Voltar ao SNFin", false, this::finish));
        mount(sv);
    }
    private void connect(String base, String token, String space, boolean save) {
        ApiClient candidate = new ApiClient(base, token, space);
        task(() -> {
            ServerAddress.normalize(candidate.base(), BuildConfig.DEBUG);
            JSONObject me = candidate.getObject("/me");
            ApiClient selected = candidate.withSpace(me.optString("space", ""));
            return new Session(selected, me, references(selected));
        }, result -> {
            api = result.client; identity = result.me; remember = save; pages = new Pages(this);
            applyReferences(result.refs);
            if (remember) {
                try { secure.save(api); } catch (Exception e) { secure.clear(); remember = false; toast("Não foi possível guardar o token."); }
            } else secure.clear();
            go("home");
        });
    }
    private static final class Session {
        final ApiClient client; final JSONObject me; final JSONArray[] refs;
        Session(ApiClient c, JSONObject m, JSONArray[] r) { client = c; me = m; refs = r; }
    }
    private JSONArray[] references(ApiClient client) throws Exception {
        return new JSONArray[] {client.getArray("/accounts"), client.getArray("/cards"), client.getArray("/categories")};
    }
    private void applyReferences(JSONArray[] refs) { accounts = refs[0]; cards = refs[1]; categories = refs[2]; }

    public <T> void task(Callable<T> work, Consumer<T> success) {
        pending++; if (overlay != null) overlay.setVisibility(View.VISIBLE);
        io.execute(() -> {
            try {
                T result = work.call();
                runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) { finished(); success.accept(result); } });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        finished();
                        if (e instanceof ApiClient.Failure && ((ApiClient.Failure)e).status == 401 && api != null) {
                            secure.clear(); api = null; login(null);
                        }
                        error(e);
                    }
                });
            }
        });
    }
    private void finished() { pending = Math.max(0, pending - 1); if (overlay != null && pending == 0) overlay.setVisibility(View.GONE); }
    public void error(Exception e) {
        String m = e.getMessage();
        if (m == null || m.isEmpty()) m = "Não foi possível concluir a operação.";
        ui.message("Não foi possível continuar", m);
    }
    public void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
    public void mutate(String method, String path, JSONObject data) {
        ApiClient c = api;
        task(() -> {
            try { c.request(method, path, data); }
            catch (ApiClient.Failure e) { throw e; }
            catch (Exception e) {
                throw new IOException("A operação pode ter sido concluída. Confira os movimentos antes de tentar novamente.", e);
            }
            try { return references(c); }
            catch (Exception e) { return null; }
        }, refs -> {
            pages.clearSelection();
            if (refs != null) { applyReferences(refs); toast("Alteração salva."); }
            render();
            if (refs == null) ui.message("Alteração salva", "Não foi possível atualizar os cadastros. Reconecte-se para atualizar os dados.");
        });
    }
    public void reload() { render(); }
    public void go(String destination) { page = destination; render(); }
    private void render() {
        if (api == null) return;
        shell = ui.column(); shell.setBackgroundColor(Ui.BG);
        LinearLayout header = ui.row(); ui.pad(header, 14); header.setBackgroundColor(Ui.INK);
        LinearLayout names = ui.column();
        ui.add(names, ui.text("Contas", 23, Ui.WHITE, true));
        ui.add(names, ui.text("Espaço · " + api.space(), 13, 0xffb6d8da, false));
        header.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(ui.button("Opções", false, this::settings));
        ui.add(shell, header);
        scroll = new ScrollView(this); scroll.setFillViewport(true);
        body = ui.column(); ui.pad(body, 16); scroll.addView(body);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout nav = ui.row(); nav.setBackgroundColor(Ui.WHITE); nav.setPadding(ui.dp(3), ui.dp(5), ui.dp(3), ui.dp(5));
        String[] keys = {"home","entries","catalog","reports","more"};
        String[] labels = {"Visão","Movimentos","Cadastros","Relatórios","Mais"};
        for (int i=0;i<keys.length;i++) {
            final String key=keys[i];
            TextView b=ui.text(labels[i], 12, key.equals(page) ? Ui.WHITE : Ui.MUTED, key.equals(page));
            b.setGravity(Gravity.CENTER); b.setMinHeight(ui.dp(46));
            if (key.equals(page)) b.setBackground(ui.shape(Ui.TEAL, 10, 0));
            b.setOnClickListener(v -> go(key)); b.setFocusable(true);
            nav.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }
        ui.add(shell, nav); mount(shell);
        switch (page) {
            case "home": pages.home(); break;
            case "entries": pages.entries(); break;
            case "catalog": pages.catalog(); break;
            case "reports": pages.reports(); break;
            case "budgets": pages.budgets(); break;
            case "audit": pages.audit(); break;
            default: pages.more();
        }
    }
    private void settings() {
        if (api == null) return;
        List<String> labels = new ArrayList<>(); List<Runnable> actions = new ArrayList<>();
        JSONArray spaces = Json.array(identity, "spaces");
        if (spaces.length() > 1) {
            labels.add("Trocar espaço");
            actions.add(() -> {
                String[] names = new String[spaces.length()];
                for (int i=0;i<names.length;i++) names[i]=spaces.optString(i);
                ui.options("Espaços autorizados", names, n -> switchSpace(names[n]));
            });
        }
        labels.add("Verificar atualização"); actions.add(this::checkUpdate);
        labels.add("Servidor e sessão"); actions.add(() -> ui.message("Sessão", api.base() + "\nEspaço · " + api.space() +
                "\nUsuário · " + identity.optString("user")));
        labels.add("Sair e apagar sessão"); actions.add(() -> ui.confirm("Sair", "Apagar a sessão deste dispositivo?", () -> {
            secure.clear(); api = null; identity = new JSONObject(); login(null);
        }));
        ui.options("Opções", labels.toArray(new String[0]), i -> actions.get(i).run());
    }
    private void switchSpace(String name) {
        ApiClient candidate = api.withSpace(name);
        task(() -> new Session(candidate, candidate.getObject("/me"), references(candidate)), s -> {
            api = s.client; identity = s.me; pages = new Pages(this); applyReferences(s.refs);
            if (remember) try { secure.save(api); } catch (Exception e) { toast("Sessão não atualizada no dispositivo."); }
            go("home");
        });
    }
    private void checkUpdate() {
        ApiClient c = api;
        task(() -> c.getObject("/app-update"), j -> {
            String name = j.optString("versionName", "Atualização");
            int code = j.optInt("versionCode");
            if (code <= BuildConfig.VERSION_CODE) { ui.message("Atualização", "Esta versão está atualizada."); return; }
            ui.confirm("Nova versão", "Baixar e instalar a versão " + name + "?", () ->
                task(() -> { UpdateInstaller.downloadAndVerify(this, c, code); return true; }, ignored -> {
                    if (getPackageManager().canRequestPackageInstalls()) installUpdate();
                    else ui.confirm("Permissão de instalação", "Permita instalar apps desta origem nas configurações para continuar.", () -> {
                        Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName()));
                        startActivityForResult(settings, 103);
                    });
                }));
        });
    }
    private void installUpdate() {
        try {
            Uri uri=UpdateProvider.uri(this);
            Intent install=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            install.setClipData(android.content.ClipData.newRawUri("Atualização",uri));
            startActivity(install);
        } catch (RuntimeException e) { error(e); }
    }
    public void pickAttachment(long id) {
        uploadEntry = id;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        startActivityForResult(i, 101);
    }
    public void saveFile(String path, String filename, String mime) {
        downloadPath = path;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(mime).putExtra(Intent.EXTRA_TITLE, filename);
        startActivityForResult(i, 102);
    }
    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (RuntimeException ignored) {}
        return "arquivo";
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 103) {
            if (getPackageManager().canRequestPackageInstalls()) installUpdate();
            else toast("Permissão de instalação não concedida.");
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null || api == null) return;
        Uri uri = data.getData(); ApiClient c = api;
        if (requestCode == 101 && uploadEntry != null) {
            long id = uploadEntry; uploadEntry = null;
            task(() -> {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("Arquivo indisponível.");
                    byte[] buf = new byte[8192]; int n;
                    while ((n=in.read(buf))!=-1) {
                        if (out.size()+n>5*1024*1024) throw new IOException("O arquivo deve ter até 5 MB.");
                        out.write(buf,0,n);
                    }
                }
                c.upload(id, displayName(uri), getContentResolver().getType(uri), out.toByteArray()); return true;
            }, ignored -> { toast("Comprovante enviado."); editors.attachments(id); });
        } else if (requestCode == 102 && downloadPath != null) {
            String path = downloadPath; downloadPath = null;
            task(() -> {
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IOException("Destino indisponível.");
                    c.download(path, out);
                }
                return true;
            }, ignored -> toast("Arquivo salvo."));
        }
    }
    @Override public void onBackPressed() {
        if (api != null && !page.equals("home")) go("home"); else super.onBackPressed();
    }
}
