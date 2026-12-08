package app.orbita.laboratorio;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Órbita en el teléfono y la tableta: lo mismo que Orbita.exe, solo el mapa (orbita.html, preparada con preparar.js),
 * a pantalla completa en un WebView. Sin los ajustes del laboratorio; con un teclado conectado, F2 los muestra.
 * - El botón o gesto de atrás hace lo mismo que Esc: cierra lo que esté abierto o sube un nivel. En Lo social, deja la app.
 * - Las barras del sistema llevan el color de fondo del mapa (Día o Noche) y no tapan nada.
 * - Las letras y los íconos vienen de internet la primera vez; sin conexión se usan los guardados.
 * - «Acerca de» (el botón de arriba del zoom) tiene «Actualizar»: baja de GitHub (repositorio público garabatoscuba/orbita,
 *   carpeta descargas) el mapa nuevo, si lo hay, y lo pone sin reinstalar; si hay una app nueva, la baja y Android pide
 *   confirmar la instalación. Al abrirse, revisa en silencio (como mucho cada 3 horas) y marca el botón con un punto.
 */
public class Principal extends Activity {

    /** De aquí bajan las novedades: la rama principal del repositorio, sea cual sea su nombre (HEAD). */
    static final String DESCARGAS = "https://raw.githubusercontent.com/garabatoscuba/orbita/HEAD/descargas/";
    static final String REPOSITORIO = "https://github.com/garabatoscuba/orbita";
    static final String ACCION_INSTALADA = "app.orbita.INSTALADA";
    static final long CADA = 3L * 60 * 60 * 1000;

    private WebView web;
    private FrameLayout raiz;
    private OnBackInvokedCallback atras;
    private SharedPreferences prefs;
    private JSONObject propia = new JSONObject(); // assets/version.json: el mapa que trae la app
    private volatile boolean trabajando;
    private volatile boolean hayNueva;
    private boolean cargada;
    private String avisoAlCargar;
    private File apkPendiente;      // app nueva bajada, esperando el permiso para instalar
    private boolean recargarLuego;  // mapa nuevo bajado mientras se instala la app

    /** Avisa a la app cuando cambia el tema (Día o Noche), con el color de fondo de la página. */
    private static final String TEMA =
        "(function(){if(window.__orbitaTema)return;window.__orbitaTema=1;"
      + "function av(){try{OrbitaApp.tema(getComputedStyle(document.body).backgroundColor);}catch(e){}}"
      + "new MutationObserver(av).observe(document.documentElement,{attributes:true,attributeFilter:['data-theme']});av();})()";

    /** Atrás: la página decide (orbitaAtras); si es una página vieja sin eso, lo de siempre. 'salir' deja la app. */
    private static final String ATRAS =
        "(function(){if(window.orbitaAtras)return orbitaAtras();"
      + "var h=document.getElementById('hoja'),a=document.getElementById('atras'),i=document.getElementById('insp');"
      + "var abierta=(h&&h.classList.contains('ver'))||(i&&i.classList.contains('ver'));"
      + "if(!abierta&&(!a||a.disabled))return 'salir';"
      + "document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true}));return 'ok';})()";

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        prefs = getSharedPreferences("orbita", MODE_PRIVATE);
        try {
            propia = new JSONObject(new String(leer(getAssets().open("version.json")), "UTF-8"));
        } catch (Exception e) {
            propia = new JSONObject();
        }
        // Recién actualizada desde «Acerca de»: se dice al abrir
        long antes = prefs.getLong("codigo", 0), ahora = codigoApp();
        if (antes != 0 && ahora > antes) avisoAlCargar = "App actualizada.";
        if (ahora != antes) prefs.edit().putLong("codigo", ahora).apply();
        boolean noche = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        raiz = new FrameLayout(this);
        web = new WebView(this);
        raiz.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(raiz);
        colores(noche ? 0xFF0C0E11 : 0xFFF2F3F5);

        // La página va dentro de las barras del sistema (y sube con el teclado al buscar)
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            raiz.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                    Insets i = in.getInsets(WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                    v.setPadding(i.left, i.top, i.right, i.bottom);
                    return WindowInsets.CONSUMED;
                }
            });
        }

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);
        s.setCacheMode(enLinea() ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_CACHE_ELSE_NETWORK);

        web.addJavascriptInterface(new Puente(), "OrbitaApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return abrirFuera(r.getUrl());
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return abrirFuera(Uri.parse(url));
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                cargada = true;
                v.evaluateJavascript(TEMA, null);
                if (hayNueva) js("window.orbitaNueva&&orbitaNueva(true)");
                if (avisoAlCargar != null) {
                    avisar("hecho", avisoAlCargar);
                    avisoAlCargar = null;
                }
            }
        });
        cargar();

        if (Build.VERSION.SDK_INT >= 33) {
            atras = new OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    volver();
                }
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, atras);
        }
    }

    // ---------- La página: la bajada de GitHub si es más nueva que la que trae la app ----------

    private File bajada() {
        return new File(getFilesDir(), "orbita.html");
    }

    private long paginaPropia() {
        return propia.optLong("pagina", 0);
    }

    private boolean usaBajada() {
        return bajada().exists() && prefs.getLong("pagina", 0) > paginaPropia();
    }

    private long paginaActual() {
        return usaBajada() ? prefs.getLong("pagina", 0) : paginaPropia();
    }

    private void cargar() {
        cargada = false;
        if (usaBajada()) {
            try {
                String html = new String(leer(new FileInputStream(bajada())), "UTF-8");
                // Misma dirección que la página de la app: comparten lo guardado (localStorage)
                web.loadDataWithBaseURL("file:///android_asset/orbita.html", html, "text/html", "UTF-8", null);
                return;
            } catch (IOException e) {
                // Si no se puede leer, la de la app
            }
        }
        web.loadUrl("file:///android_asset/orbita.html");
    }

    // ---------- Actualizar ----------

    private long codigoApp() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private String nombreApp() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    private JSONObject remota() throws IOException, JSONException {
        byte[] b = bajar(DESCARGAS + "version.json?t=" + System.currentTimeMillis());
        prefs.edit().putLong("revisado", System.currentTimeMillis()).apply();
        return new JSONObject(new String(b, "UTF-8"));
    }

    /** Al volver a la app: mira en silencio si hay algo nuevo, como mucho cada 3 horas, y marca el botón. */
    private void revisarEnSilencio() {
        if (trabajando || !enLinea()) return;
        if (System.currentTimeMillis() - prefs.getLong("revisado", 0) < CADA) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject r = remota();
                    final boolean si = r.optLong("pagina", 0) > paginaActual() || r.optLong("app", 0) > codigoApp();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            hayNueva = si;
                            if (cargada) js("window.orbitaNueva&&orbitaNueva(" + si + ")");
                        }
                    });
                } catch (Exception e) {
                    // En silencio: ya lo intentará otra vez
                }
            }
        }).start();
    }

    private void actualizar() {
        if (trabajando) return;
        if (!enLinea()) {
            avisar("error", "Sin conexión. Conéctate a internet y vuelve a tocar Actualizar.");
            return;
        }
        trabajando = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean sigue = false;
                try {
                    avisar("buscando", "Buscando novedades…");
                    JSONObject r = remota();
                    long pag = r.optLong("pagina", 0), app = r.optLong("app", 0);
                    boolean pagNueva = pag > paginaActual(), appNueva = app > codigoApp();
                    if (!pagNueva && !appNueva) {
                        hayNueva = false;
                        avisar("al-dia", "Ya tienes la última versión.");
                        return;
                    }
                    if (pagNueva) {
                        avisar("bajando", "Bajando el mapa nuevo…");
                        String sha = r.optString("paginaSha");
                        byte[] b = bajar(DESCARGAS + "orbita.html?v=" + sha);
                        if (!sha.equals(sha256(b))) throw new Aviso(TODAVIA);
                        if (b.length < 10000 || !new String(b, "UTF-8").contains("</html>")) throw new Aviso(TODAVIA);
                        File nueva = new File(getFilesDir(), "orbita.nueva");
                        escribir(nueva, b);
                        if (!nueva.renameTo(bajada())) {
                            bajada().delete();
                            if (!nueva.renameTo(bajada())) throw new IOException("no se pudo guardar");
                        }
                        prefs.edit().putLong("pagina", pag).putString("paginaFecha", r.optString("paginaFecha")).apply();
                    }
                    if (appNueva) {
                        avisar("bajando", "Bajando la app nueva…");
                        String sha = r.optString("appSha");
                        byte[] b = bajar(DESCARGAS + "Orbita.apk?v=" + sha);
                        if (!sha.equals(sha256(b))) throw new Aviso(TODAVIA);
                        File apk = new File(getCacheDir(), "Orbita.apk");
                        escribir(apk, b);
                        PackageInfo pi = getPackageManager().getPackageArchiveInfo(apk.getPath(), 0);
                        if (pi == null || !getPackageName().equals(pi.packageName)) {
                            throw new Aviso("Lo que bajó de GitHub no es la app de Órbita. No la instalé.");
                        }
                        recargarLuego = pagNueva;
                        sigue = true;
                        final File f = apk;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                instalarOPedirPermiso(f);
                            }
                        });
                        return;
                    }
                    // Solo el mapa: se pone ya, sin reinstalar
                    hayNueva = false;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            avisoAlCargar = "Mapa actualizado.";
                            cargar();
                        }
                    });
                } catch (Aviso e) {
                    avisar("error", e.getMessage());
                } catch (IOException e) {
                    avisar("error", "No pude hablar con GitHub. Revisa que haya internet y vuelve a probar.");
                } catch (Exception e) {
                    avisar("error", "Algo falló al actualizar (" + e.getClass().getSimpleName() + "). Vuelve a probar.");
                } finally {
                    if (!sigue) trabajando = false;
                }
            }
        }).start();
    }

    private static final String TODAVIA =
        "GitHub todavía está preparando la versión nueva. Prueba otra vez en unos minutos.";

    /** Android pide, una sola vez, permiso para que Órbita instale su versión nueva. */
    private void instalarOPedirPermiso(File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            apkPendiente = apk;
            avisar("permiso", "Android pide permiso una vez: activa «Permitir de esta fuente» y vuelve aquí.");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                // Sin esa pantalla: que lo busque en Ajustes
            }
            trabajando = false;
            return;
        }
        instalar(apk);
    }

    private void instalar(File apk) {
        apkPendiente = null;
        avisar("instalando", "Android te pedirá confirmar la instalación…");
        PackageInstaller.Session s = null;
        try {
            PackageInstaller pk = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams sp =
                    new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            sp.setAppPackageName(getPackageName());
            int id = pk.createSession(sp);
            s = pk.openSession(id);
            OutputStream o = s.openWrite("orbita.apk", 0, apk.length());
            InputStream in = new FileInputStream(apk);
            try {
                copiar(in, o);
                s.fsync(o);
            } finally {
                in.close();
                o.close();
            }
            Intent i = new Intent(this, Principal.class).setAction(ACCION_INSTALADA);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getActivity(this, id, i, fl).getIntentSender());
            s.close();
        } catch (Exception e) {
            if (s != null) s.abandon();
            avisar("error", "No pude empezar la instalación. Te abro la descarga en el navegador.");
            abrirFuera(Uri.parse(DESCARGAS + "Orbita.apk"));
            despuesDeApp();
        }
        trabajando = false;
    }

    /** Lo que responde el instalador de Android. */
    @Override
    protected void onNewIntent(Intent in) {
        super.onNewIntent(in);
        if (in == null || !ACCION_INSTALADA.equals(in.getAction())) return;
        int st = in.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @SuppressWarnings("deprecation")
            Intent confirmar = in.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirmar != null) {
                try {
                    startActivity(confirmar);
                    return;
                } catch (Exception e) {
                    // Sigue abajo como error
                }
            }
            st = PackageInstaller.STATUS_FAILURE;
        }
        if (st == PackageInstaller.STATUS_SUCCESS) {
            avisar("hecho", "App actualizada.");
            return;
        }
        if (st == PackageInstaller.STATUS_FAILURE_ABORTED) {
            avisar("error", "La app nueva no se instaló. Cuando quieras, vuelve a tocar Actualizar.");
        } else if (st == PackageInstaller.STATUS_FAILURE_CONFLICT || st == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) {
            avisar("error", "Android no dejó poner la app nueva encima de esta. Bájala desde GitHub e instálala a mano.");
        } else {
            String m = in.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            avisar("error", "La app nueva no se pudo instalar" + (m != null ? " (" + m + ")" : "") + ".");
        }
        despuesDeApp();
    }

    /** Si además había mapa nuevo y la app no se reinstaló, se pone ahora. */
    private void despuesDeApp() {
        if (!recargarLuego) return;
        recargarLuego = false;
        avisoAlCargar = "Mapa actualizado. La app nueva quedó sin instalar.";
        cargar();
    }

    // ---------- Puente con la página ----------

    private void js(String codigo) {
        if (web != null) web.evaluateJavascript(codigo, null);
    }

    private void avisar(final String estado, final String texto) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject o = new JSONObject().put("estado", estado).put("texto", texto);
                    if ("al-dia".equals(estado) || "hecho".equals(estado)) o.put("nueva", false);
                    js("window.orbitaAviso&&orbitaAviso(" + o + ")");
                } catch (JSONException e) {
                    // no pasa
                }
            }
        });
    }

    private class Puente {
        private final Pattern RGB = Pattern.compile("(\\d+)\\D+(\\d+)\\D+(\\d+)");

        @JavascriptInterface
        public void tema(String css) {
            if (css == null) return;
            Matcher m = RGB.matcher(css);
            if (!m.find()) return;
            final int c = 0xFF000000 | (Integer.parseInt(m.group(1)) << 16)
                    | (Integer.parseInt(m.group(2)) << 8) | Integer.parseInt(m.group(3));
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    colores(c);
                }
            });
        }

        /** Lo que muestra «Acerca de». */
        @JavascriptInterface
        public String version() {
            try {
                boolean b = usaBajada();
                return new JSONObject()
                        .put("app", nombreApp())
                        .put("appCodigo", codigoApp())
                        .put("appFecha", propia.optString("appFecha"))
                        .put("pagina", paginaActual())
                        .put("paginaFecha", b ? prefs.getString("paginaFecha", "") : propia.optString("paginaFecha"))
                        .put("nueva", hayNueva)
                        .put("trabajando", trabajando)
                        .put("repositorio", REPOSITORIO)
                        .toString();
            } catch (JSONException e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public void actualizar() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Principal.this.actualizar();
                }
            });
        }
    }

    // ---------- Atrás, enlaces, red, colores ----------

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        volver();
    }

    private void volver() {
        if (web == null) {
            moveTaskToBack(true);
            return;
        }
        web.evaluateJavascript(ATRAS, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String r) {
                if (r == null || !r.contains("ok")) moveTaskToBack(true);
            }
        });
    }

    /** Los enlaces de fuera (http, https) se abren en el navegador; los de dentro, en la app. */
    private boolean abrirFuera(Uri u) {
        String sc = u.getScheme();
        if ("http".equals(sc) || "https".equals(sc)) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            } catch (Exception e) {
                // Sin navegador: no pasa nada
            }
            return true;
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private boolean enLinea() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return true;
        NetworkInfo ni = cm.getActiveNetworkInfo();
        return ni != null && ni.isConnected();
    }

    /** Fondo y barras del sistema del color de la página; iconos oscuros si el fondo es claro. */
    @SuppressWarnings("deprecation")
    private void colores(int c) {
        raiz.setBackgroundColor(c);
        web.setBackgroundColor(c);
        Window w = getWindow();
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        boolean claro = (0.299 * r + 0.587 * g + 0.114 * b) > 140;
        if (Build.VERSION.SDK_INT < 35) {
            w.setStatusBarColor(c);
            w.setNavigationBarColor(c);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ic = w.getInsetsController();
            if (ic != null) {
                int m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ic.setSystemBarsAppearance(claro ? m : 0, m);
            }
        } else {
            View d = w.getDecorView();
            int f = d.getSystemUiVisibility();
            int luz = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    | (Build.VERSION.SDK_INT >= 26 ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
            d.setSystemUiVisibility(claro ? (f | luz) : (f & ~luz));
        }
    }

    // ---------- Archivos y red ----------

    private static class Aviso extends Exception {
        Aviso(String m) {
            super(m);
        }
    }

    private static byte[] bajar(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        c.setRequestProperty("Cache-Control", "no-cache");
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            return leer(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    private static byte[] leer(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            copiar(in, o);
            return o.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void copiar(InputStream in, OutputStream o) throws IOException {
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
    }

    private static void escribir(File f, byte[] b) throws IOException {
        FileOutputStream o = new FileOutputStream(f);
        try {
            o.write(b);
            o.getFD().sync();
        } finally {
            o.close();
        }
    }

    private static String sha256(byte[] b) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(b);
            StringBuilder s = new StringBuilder();
            for (byte x : d) s.append(String.format("%02x", x));
            return s.toString();
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        // Volvió de dar el permiso para instalar: sigue sola
        if (apkPendiente != null && (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls())) {
            trabajando = true;
            instalar(apkPendiente);
        } else if (apkPendiente != null) {
            avisar("error", "Sin ese permiso no puedo poner la app nueva. Cuando quieras, vuelve a tocar Actualizar.");
            apkPendiente = null;
            despuesDeApp();
        } else {
            revisarEnSilencio();
        }
    }

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= 33 && atras != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(atras);
        }
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
