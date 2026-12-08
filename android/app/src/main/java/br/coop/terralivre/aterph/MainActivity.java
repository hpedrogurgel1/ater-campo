package br.coop.terralivre.aterph;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ATERPH para Android: uma WebView que abre o app publicado no GitHub Pages
 * (assim ele se atualiza sozinho e continua funcionando offline pelo service worker)
 * e dá ao app o que o navegador comum não dá: gravar as fotos direto na galeria
 * (Pictures/ATERPH) e as exportações em Download/ATERPH.
 */
public class MainActivity extends Activity {

    static final String ENDERECO = "https://hpedrogurgel1.github.io/ater-campo/";
    static final String HOST = "hpedrogurgel1.github.io";
    static final String CAMINHO = "/ater-campo/";

    static final int PEDIDO_CAMERA = 1, PEDIDO_LOCAL = 2, PEDIDO_ARQUIVO = 3, PEDIDO_GRAVAR = 4;

    WebView web;
    PermissionRequest pedidoCamera;
    String origemGeo;
    GeolocationPermissions.Callback retornoGeo;
    ValueCallback<Uri[]> retornoArquivo;
    Uri fotoCamera;   // foto que a câmera do celular está gravando (plano B)
    /** endereço da página aberta agora; a ponte só funciona para o próprio app */
    volatile String paginaAtual = "";

    static boolean ehDoApp(Uri u) {
        return u != null && "https".equals(u.getScheme()) && HOST.equals(u.getHost())
                && u.getPath() != null && u.getPath().startsWith(CAMINHO);
    }

    @Override
    protected void onCreate(Bundle salvo) {
        super.onCreate(salvo);
        web = new WebView(this);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setGeolocationEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        web.addJavascriptInterface(new Ponte(), "ATERPH");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (ehDoApp(r.getUrl())) return false;
                // qualquer outro endereço abre fora do app (no navegador)
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) {}
                return true;
            }

            @Override
            public void doUpdateVisitedHistory(WebView v, String url, boolean recarregou) {
                paginaAtual = url == null ? "" : url;
            }

            @Override
            public void onPageStarted(WebView v, String url, android.graphics.Bitmap icone) {
                paginaAtual = url == null ? "" : url;
            }

            // O próprio APK guarda uma cópia dos arquivos do app: com internet pega a versão nova do site
            // (e atualiza a cópia); sem internet, ou se o Android tiver limpado os dados do navegador interno,
            // abre a cópia guardada (ou a que veio dentro do APK). Assim nunca aparece a tela de "sem internet".
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return arquivoDoSite(r);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest p) {
                runOnUiThread(() -> {
                    // a origem chega só com o domínio (https://hpedrogurgel1.github.io/), sem a pasta /ater-campo/
                    if (p.getOrigin() == null || !HOST.equals(p.getOrigin().getHost())) { p.deny(); return; }
                    if (temPermissao(Manifest.permission.CAMERA)) concederCamera(p);
                    else { pedidoCamera = p; requestPermissions(new String[]{Manifest.permission.CAMERA}, PEDIDO_CAMERA); }
                });
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origem, GeolocationPermissions.Callback cb) {
                if (!HOST.equals(Uri.parse(origem).getHost())) { cb.invoke(origem, false, false); return; }
                if (temPermissao(Manifest.permission.ACCESS_FINE_LOCATION)) { cb.invoke(origem, true, false); return; }
                origemGeo = origem; retornoGeo = cb;
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, PEDIDO_LOCAL);
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (retornoArquivo != null) retornoArquivo.onReceiveValue(null);
                retornoArquivo = cb;
                try {
                    // Não usa params.createIntent(): ele passa ".csv"/".zip" como se fosse tipo de arquivo
                    // e o seletor do Android não deixa escolher nada. Imagens filtram por image/*; o resto aceita tudo
                    // (planilha CSV e backup .zip chegam com tipos variados conforme o app de origem).
                    boolean soImagem = true;
                    for (String t : params.getAcceptTypes()) if (t == null || !t.trim().startsWith("image/")) soImagem = false;
                    if (soImagem && params.isCaptureEnabled()) {
                        // campo "tirar foto": abre a câmera do celular e grava num arquivo temporário do app
                        File dir = new File(getCacheDir(), "camera");
                        if (!dir.exists()) dir.mkdirs();
                        File[] velhos = dir.listFiles();
                        if (velhos != null) for (File f : velhos) //noinspection ResultOfMethodCallIgnored
                            f.delete();
                        fotoCamera = Uri.parse("content://" + getPackageName() + ".temp/foto_" + System.currentTimeMillis() + ".jpg");
                        Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        cam.putExtra(MediaStore.EXTRA_OUTPUT, fotoCamera);
                        cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivityForResult(cam, PEDIDO_ARQUIVO);
                        return true;
                    }
                    fotoCamera = null;
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType(soImagem ? "image/*" : "*/*");
                    if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(Intent.createChooser(i, "Escolher arquivo"), PEDIDO_ARQUIVO);
                } catch (Exception e) {
                    retornoArquivo = null;
                    return false;
                }
                return true;
            }
        });

        // Pede logo ao abrir: câmera, localização precisa e (Android 9 ou anterior) gravar na galeria.
        // Assim não aparecem dois pedidos ao mesmo tempo no meio da visita.
        List<String> faltam = new ArrayList<>();
        for (String p : new String[]{Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION})
            if (!temPermissao(p)) faltam.add(p);
        if (Build.VERSION.SDK_INT < 29 && !temPermissao(Manifest.permission.WRITE_EXTERNAL_STORAGE)) faltam.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        if (!faltam.isEmpty()) requestPermissions(faltam.toArray(new String[0]), PEDIDO_GRAVAR);

        if (salvo != null) web.restoreState(salvo);
        else web.loadUrl(ENDERECO);
    }

    /* ================= cópia dos arquivos do site ================= */

    static final String[] ARQUIVOS_SITE = {"index.html", "jszip.min.js", "sw.js", "manifest.json", "icon-192.png", "icon-512.png"};

    WebResourceResponse arquivoDoSite(WebResourceRequest r) {
        Uri u = r.getUrl();
        if (!"GET".equals(r.getMethod()) || !ehDoApp(u)) return null;
        String nome = u.getPath().substring(CAMINHO.length());
        if (nome.isEmpty()) nome = "index.html";
        boolean conhecido = false;
        for (String a : ARQUIVOS_SITE) if (a.equals(nome)) conhecido = true;
        if (!conhecido) return null;
        File copia = new File(new File(getFilesDir(), "site"), nome);
        byte[] dados = null;
        // 1) rede, com prazo curto (sinal fraco no campo)
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(ENDERECO + nome).openConnection();
            c.setConnectTimeout(4000); c.setReadTimeout(6000); c.setUseCaches(false);
            c.setRequestProperty("Cache-Control", "no-cache");
            if (c.getResponseCode() == 200) {
                try (InputStream in = c.getInputStream()) { dados = lerTudo(in); }
                if (dados.length > 0) {
                    copia.getParentFile().mkdirs();
                    File tmp = new File(copia.getPath() + ".tmp");
                    try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(dados); }
                    //noinspection ResultOfMethodCallIgnored
                    tmp.renameTo(copia);
                }
            }
            c.disconnect();
        } catch (Exception ignored) { dados = null; }
        // 2) cópia guardada no aparelho  3) cópia que veio dentro do APK
        try {
            if (dados == null && copia.exists()) try (InputStream in = new FileInputStream(copia)) { dados = lerTudo(in); }
            if (dados == null) try (InputStream in = getAssets().open("site/" + nome)) { dados = lerTudo(in); }
        } catch (Exception ignored) {}
        if (dados == null) return null;
        String mime = nome.endsWith(".html") ? "text/html" : nome.endsWith(".js") ? "application/javascript"
                : nome.endsWith(".json") ? "application/manifest+json" : "image/png";
        Map<String, String> cab = new HashMap<>();
        cab.put("Cache-Control", "no-cache");
        if (nome.equals("sw.js")) cab.put("Service-Worker-Allowed", CAMINHO);
        return new WebResourceResponse(mime, mime.startsWith("image") ? null : "utf-8", 200, "OK", cab, new ByteArrayInputStream(dados));
    }

    static byte[] lerTudo(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        return b.toByteArray();
    }

    boolean temPermissao(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    void concederCamera(PermissionRequest p) {
        List<String> ok = new ArrayList<>();
        for (String r : p.getResources()) if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) ok.add(r);
        if (ok.isEmpty()) p.deny(); else p.grant(ok.toArray(new String[0]));
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] perms, int[] res) {
        boolean deu = false;
        for (int r : res) if (r == PackageManager.PERMISSION_GRANTED) deu = true;
        if (pedido == PEDIDO_CAMERA && pedidoCamera != null) {
            if (deu) concederCamera(pedidoCamera); else pedidoCamera.deny();
            pedidoCamera = null;
        } else if (pedido == PEDIDO_LOCAL && retornoGeo != null) {
            retornoGeo.invoke(origemGeo, deu, false);
            retornoGeo = null;
        }
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        if (pedido != PEDIDO_ARQUIVO || retornoArquivo == null) { super.onActivityResult(pedido, resultado, dados); return; }
        Uri[] escolhidos = null;
        if (fotoCamera != null) {
            File f = new File(new File(getCacheDir(), "camera"), fotoCamera.getLastPathSegment());
            if (resultado == RESULT_OK && f.length() > 0) escolhidos = new Uri[]{fotoCamera};
            fotoCamera = null;
        } else if (resultado == RESULT_OK && dados != null) {
            if (dados.getClipData() != null) {
                int n = dados.getClipData().getItemCount();
                escolhidos = new Uri[n];
                for (int i = 0; i < n; i++) escolhidos[i] = dados.getClipData().getItemAt(i).getUri();
            } else if (dados.getData() != null) {
                escolhidos = new Uri[]{dados.getData()};
            }
        }
        retornoArquivo.onReceiveValue(escolhidos);
        retornoArquivo = null;
    }

    /** Botão voltar do celular: volta uma tela dentro do app; na tela inicial, sai. */
    @Override
    public void onBackPressed() {
        web.evaluateJavascript(
                "(function(){try{var c=document.querySelector('.camera [data-fechar]');if(c){c.click();return 1}"
                        + "var m=document.querySelector('.foto-grande');if(m){m.click();return 1}"
                        + "if(typeof pilha!=='undefined'&&pilha.length>1){voltar();return 1}}catch(e){}return 0})()",
                r -> { if (!"1".equals(r)) { if (web.canGoBack()) web.goBack(); else finish(); } });
    }

    @Override protected void onPause() { super.onPause(); web.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }

    /* ================= ponte com o app (window.ATERPH) ================= */

    static class Gravando {
        OutputStream saida;
        Uri uri;            // Android 10+
        File arquivo;       // Android 9 ou anterior
        String mime;
        File interno;       // cópia de segurança: grava em .tmp e só troca pelo definitivo no final
    }

    class Ponte {
        final Map<String, Gravando> abertos = new HashMap<>();
        int contador = 0;

        boolean permitido() {
            return ehDoApp(Uri.parse(paginaAtual));
        }

        /** limpa cada parte do caminho (sem "..", sem barras invertidas, sem caracteres proibidos) */
        String[] partes(String nome) {
            List<String> ok = new ArrayList<>();
            for (String p : nome.replace('\\', '/').split("/")) {
                p = p.replaceAll("[\\x00-\\x1f<>:\"|?*]", "_").trim();
                if (p.isEmpty() || p.equals(".") || p.equals("..")) continue;
                ok.add(p);
            }
            if (ok.isEmpty()) ok.add("arquivo");
            return ok.toArray(new String[0]);
        }

        /** destino "fotos" → Pictures/ATERPH; qualquer outro → Download/ATERPH/(subpastas do nome) */
        @JavascriptInterface
        public synchronized String abrir(String nome, String mime, String destino) {
            if (!permitido()) return "";
            try {
                String[] p = partes(nome);
                String arquivo = p[p.length - 1];
                StringBuilder sub = new StringBuilder();
                for (int i = 0; i < p.length - 1; i++) sub.append('/').append(p[i]);
                boolean foto = "fotos".equals(destino);
                String raiz = foto ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_DOWNLOADS;
                String pasta = raiz + "/ATERPH" + sub;

                Gravando g = new Gravando();
                g.mime = mime == null || mime.isEmpty() ? "application/octet-stream" : mime;
                if ("interno".equals(destino)) {
                    File f = fotoInterna(arquivo);
                    if (f == null) return "";
                    g.interno = f;
                    g.arquivo = new File(f.getPath() + ".tmp");
                    g.saida = new FileOutputStream(g.arquivo);
                } else if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, arquivo);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, g.mime);
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, pasta);
                    cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    Uri colecao = foto ? MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                                       : MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                    g.uri = getContentResolver().insert(colecao, cv);
                    if (g.uri == null) return "";
                    g.saida = getContentResolver().openOutputStream(g.uri);
                } else {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(raiz), "ATERPH" + sub);
                    if (!dir.exists() && !dir.mkdirs()) return "";
                    File f = new File(dir, arquivo);
                    String base = arquivo, ext = "";
                    int ponto = arquivo.lastIndexOf('.');
                    if (ponto > 0) { base = arquivo.substring(0, ponto); ext = arquivo.substring(ponto); }
                    for (int n = 2; f.exists(); n++) f = new File(dir, base + " (" + n + ")" + ext);
                    g.arquivo = f;
                    g.saida = new FileOutputStream(f);
                }
                String id = "g" + (++contador);
                abertos.put(id, g);
                return id;
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public synchronized boolean parte(String id, String base64) {
            Gravando g = abertos.get(id);
            if (g == null) return false;
            try { g.saida.write(Base64.decode(base64, Base64.DEFAULT)); return true; }
            catch (Exception e) { return false; }
        }

        @JavascriptInterface
        public synchronized String fechar(String id) {
            Gravando g = abertos.remove(id);
            if (g == null) return "arquivo não encontrado";
            try {
                g.saida.close();
                if (g.interno != null) {
                    if (!g.arquivo.renameTo(g.interno)) throw new java.io.IOException("não renomeou");
                } else if (g.uri != null) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    getContentResolver().update(g.uri, cv, null, null);
                } else if (g.arquivo != null) {
                    MediaScannerConnection.scanFile(MainActivity.this, new String[]{g.arquivo.getAbsolutePath()}, new String[]{g.mime}, null);
                }
                return "ok";
            } catch (Exception e) {
                apagar(g);
                return "erro: " + e.getMessage();
            }
        }

        @JavascriptInterface
        public synchronized void cancelar(String id) {
            Gravando g = abertos.remove(id);
            if (g != null) apagar(g);
        }

        /* ---- cópia de segurança dos dados (pasta privada do app, fora do navegador interno) ----
           O Android pode limpar os dados do navegador interno quando falta espaço; esta pasta ele não limpa.
           Só some se o app for desinstalado ou se usarem "Limpar dados/armazenamento" do app. */

        File pastaEspelho() { File d = new File(getFilesDir(), "espelho"); if (!d.exists()) d.mkdirs(); return d; }

        @JavascriptInterface
        public synchronized boolean guardarDados(String json) {
            if (!permitido() || json == null) return false;
            try {
                File d = pastaEspelho(), atual = new File(d, "dados.json"), tmp = new File(d, "dados.json.tmp"), anterior = new File(d, "dados_anterior.json");
                try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(json.getBytes(StandardCharsets.UTF_8)); o.getFD().sync(); }
                if (atual.exists()) { anterior.delete(); atual.renameTo(anterior); }
                return tmp.renameTo(atual);
            } catch (Exception e) { return false; }
        }

        @JavascriptInterface
        public synchronized String lerDados() {
            if (!permitido()) return "";
            for (String n : new String[]{"dados.json", "dados_anterior.json"}) {
                File f = new File(pastaEspelho(), n);
                if (!f.exists()) continue;
                try (InputStream in = new FileInputStream(f)) { return new String(lerTudo(in), StandardCharsets.UTF_8); }
                catch (Exception ignored) {}
            }
            return "";
        }

        File fotoInterna(String nome) {
            if (nome == null || !nome.matches("[A-Za-z0-9_-]{1,80}\\.jpg")) return null;
            File d = new File(pastaEspelho(), "fotos");
            if (!d.exists()) d.mkdirs();
            return new File(d, nome);
        }

        @JavascriptInterface
        public long tamanhoFoto(String nome) {
            if (!permitido()) return -1;
            File f = fotoInterna(nome);
            return f != null && f.exists() ? f.length() : -1;
        }

        /** pedaço da foto em base64 (para a recuperação ler aos poucos) */
        @JavascriptInterface
        public String lerFoto(String nome, long inicio, int qtd) {
            if (!permitido()) return "";
            File f = fotoInterna(nome);
            if (f == null || !f.exists()) return "";
            try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
                raf.seek(inicio);
                byte[] b = new byte[(int) Math.max(0, Math.min(qtd, f.length() - inicio))];
                raf.readFully(b);
                return Base64.encodeToString(b, Base64.NO_WRAP);
            } catch (Exception e) { return ""; }
        }

        @JavascriptInterface
        public void apagarFoto(String nome) {
            if (!permitido()) return;
            File f = fotoInterna(nome);
            if (f != null) //noinspection ResultOfMethodCallIgnored
                f.delete();
        }

        void apagar(Gravando g) {
            try { g.saida.close(); } catch (Exception ignored) {}
            ContentResolver cr = getContentResolver();
            try { if (g.uri != null) cr.delete(g.uri, null, null); } catch (Exception ignored) {}
            if (g.arquivo != null) //noinspection ResultOfMethodCallIgnored
                g.arquivo.delete();
        }
    }
}
