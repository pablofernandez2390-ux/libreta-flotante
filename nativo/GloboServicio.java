package uy.libretaflotante.app;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

/**
 * El globo que flota sobre las otras apps, sus tres opciones y el panel de la libreta.
 * El panel muestra la misma interfaz que la app (index.html), en una ventana chica.
 */
public class GloboServicio extends Service {

    private static final int NARANJA = 0xFFB8430A;
    private static final int NEGRO = 0xFF1C1B22;
    private static final String CANAL = "globo";
    private static final String OCULTAR = "ocultar";
    private static GloboServicio actual = null;

    private final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager vm;
    private Dibujo globo;
    private WindowManager.LayoutParams mg;
    private FrameLayout menu;
    private Dibujo cesto;
    private Panel panel;
    private WindowManager.LayoutParams mp;
    private WebView web;
    private boolean lista = false;
    private boolean grande = false;
    private boolean escribiendo = false;
    private int panelY = -1;
    private String pendiente = null;

    static boolean activo() {
        return actual != null && actual.globo != null;
    }

    static void encender(Context c) {
        Almacen.ajustes(c).edit().putBoolean("globo", true).apply();
        ContextCompat.startForegroundService(c, new Intent(c, GloboServicio.class));
    }

    static void apagar(Context c) {
        Almacen.ajustes(c).edit().putBoolean("globo", false).apply();
        c.stopService(new Intent(c, GloboServicio.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        actual = this;
        vm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
    }

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(1, aviso(), 1 << 30);   // tipo "uso especial"
            else startForeground(1, aviso());
        } catch (Throwable t) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (i != null && OCULTAR.equals(i.getAction())) {
            apagar(this);
            return START_NOT_STICKY;
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (globo == null) ponerGlobo();
        return START_STICKY;
    }

    @SuppressWarnings("deprecation")
    private Notification aviso() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager m = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            m.createNotificationChannel(new NotificationChannel(CANAL, "Globo flotante", NotificationManager.IMPORTANCE_MIN));
        }
        int f = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent abrir = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), f);
        PendingIntent ocultar = PendingIntent.getService(this, 1, new Intent(this, GloboServicio.class).setAction(OCULTAR), f);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_menu_edit).setContentTitle("Libreta a mano").setContentText("El globo está en pantalla")
            .setContentIntent(abrir).setOngoing(true)
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Ocultar el globo", ocultar).build()).build();
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    @SuppressWarnings("deprecation")
    private Point pantalla() {
        Point p = new Point();
        vm.getDefaultDisplay().getSize(p);
        return p;
    }

    @SuppressWarnings("deprecation")
    private WindowManager.LayoutParams ventana(int ancho, int alto, int marcas) {
        int tipo = Build.VERSION.SDK_INT >= 26 ? 2038 : WindowManager.LayoutParams.TYPE_PHONE;   // 2038: sobre otras apps
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(ancho, alto, tipo, marcas, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        return p;
    }

    private void quitar(View v) {
        if (v == null) return;
        try {
            vm.removeView(v);
        } catch (Throwable t) {
            // ya no estaba
        }
    }

    /* ---------- El globo ---------- */

    @SuppressLint("ClickableViewAccessibility")
    private void ponerGlobo() {
        globo = new Dibujo(this, Dibujo.LIBRETA, NARANJA, 0xFFFFFFFF, "Abrir la libreta");
        mg = ventana(dp(54), dp(54), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        ubicarGlobo();
        final int tope = ViewConfiguration.get(this).getScaledTouchSlop();
        globo.setOnClickListener(v -> abrirMenu());
        globo.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            int gx, gy;
            boolean mueve;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x0 = e.getRawX();
                        y0 = e.getRawY();
                        gx = mg.x;
                        gy = mg.y;
                        mueve = false;
                        v.setAlpha(1f);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                        if (!mueve && Math.hypot(dx, dy) > tope) {
                            mueve = true;
                            mostrarCesto();
                        }
                        if (mueve) {
                            Point s = pantalla();
                            mg.x = Math.max(0, Math.min(s.x - mg.width, gx + Math.round(dx)));
                            mg.y = Math.max(0, Math.min(s.y - mg.height, gy + Math.round(dy)));
                            vm.updateViewLayout(globo, mg);
                            if (cesto != null) cesto.setAlpha(enCesto() ? 1f : 0.6f);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.setAlpha(0.85f);
                        if (!mueve) {
                            if (e.getActionMasked() == MotionEvent.ACTION_UP) v.performClick();
                            return true;
                        }
                        boolean fuera = enCesto();
                        quitar(cesto);
                        cesto = null;
                        if (fuera) {
                            decir("Globo oculto. Lo volvés a mostrar desde la app.");
                            apagar(GloboServicio.this);
                            return true;
                        }
                        Point s = pantalla();
                        Almacen.ajustes(GloboServicio.this).edit().putBoolean("izquierda", mg.x + mg.width / 2 < s.x / 2)
                            .putFloat("altura", mg.y / (float) Math.max(1, s.y - mg.height)).apply();
                        ubicarGlobo();
                        vm.updateViewLayout(globo, mg);
                        return true;
                    default:
                        return false;
                }
            }
        });
        globo.setAlpha(0.85f);
        vm.addView(globo, mg);
    }

    private void ubicarGlobo() {
        Point s = pantalla();
        mg.x = Almacen.ajustes(this).getBoolean("izquierda", false) ? 0 : s.x - mg.width;
        mg.y = Math.round(Almacen.ajustes(this).getFloat("altura", 0.35f) * (s.y - mg.height));
    }

    /** Arrastrando el globo hasta la cruz de abajo se oculta */
    private void mostrarCesto() {
        cesto = new Dibujo(this, Dibujo.CERRAR, NEGRO, 0xFFFFFFFF, "Soltar acá para ocultar el globo");
        cesto.setAlpha(0.6f);
        WindowManager.LayoutParams p = ventana(dp(64), dp(64), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        Point s = pantalla();
        p.x = (s.x - p.width) / 2;
        p.y = s.y - p.height - dp(72);
        vm.addView(cesto, p);
    }

    private boolean enCesto() {
        Point s = pantalla();
        return Math.hypot(mg.x + mg.width / 2f - s.x / 2f, mg.y + mg.height / 2f - (s.y - dp(104))) < dp(66);
    }

    /* ---------- Las tres opciones alrededor del globo ---------- */

    private void abrirMenu() {
        if (menu != null) return;
        menu = new FrameLayout(this);
        menu.setBackgroundColor(0x66000000);
        menu.setOnClickListener(v -> cerrarMenu());
        Point s = pantalla();
        boolean izq = mg.x + mg.width / 2 < s.x / 2;
        int cx = mg.x + mg.width / 2, cy = mg.y + mg.height / 2, paso = dp(72), lado = dp(56);
        int centro = Math.max(paso + dp(44), Math.min(s.y - paso - dp(44), cy));
        String[] n = { "Mis notas", "Guardar lo copiado", "Nueva nota" }, r = { "lista", "copiado", "nueva" };
        int[] d = { Dibujo.LIBRETA, Dibujo.GUARDAR, Dibujo.NUEVA };
        for (int i = 0; i < 3; i++) {
            final String ruta = r[i];
            int y = centro + (i - 1) * paso, lejos = Math.max(dp(66), dp(92) - Math.abs(y - cy) * 3 / 10), x = cx + (izq ? lejos : -lejos);
            LinearLayout f = new LinearLayout(this);
            f.setOrientation(LinearLayout.HORIZONTAL);
            f.setGravity(Gravity.CENTER_VERTICAL);
            Dibujo b = new Dibujo(this, d[i], NEGRO, 0xFFFFFFFF, null);
            TextView t = new TextView(this);
            t.setText(n[i]);
            t.setTextColor(0xFFFFFFFF);
            t.setTextSize(16);
            t.setPadding(dp(14), dp(8), dp(14), dp(8));
            GradientDrawable g = new GradientDrawable();
            g.setColor(NEGRO);
            g.setCornerRadius(dp(18));
            t.setBackground(g);
            LinearLayout.LayoutParams lt = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lt.setMargins(dp(8), 0, dp(8), 0);
            if (izq) {
                f.addView(b, new LinearLayout.LayoutParams(lado, lado));
                f.addView(t, lt);
            } else {
                f.addView(t, lt);
                f.addView(b, new LinearLayout.LayoutParams(lado, lado));
            }
            f.setOnClickListener(v -> {
                cerrarMenu();
                abrirPanel(ruta);
            });
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, lado, Gravity.TOP | (izq ? Gravity.LEFT : Gravity.RIGHT));
            p.topMargin = y - lado / 2;
            if (izq) p.leftMargin = x - lado / 2;
            else p.rightMargin = s.x - x - lado / 2;
            menu.addView(f, p);
            f.setAlpha(0f);
            f.setTranslationX(cx - x);
            f.setTranslationY(cy - y);
            f.animate().alpha(1f).translationX(0).translationY(0).setStartDelay(i * 25L).setDuration(170).start();
        }
        vm.addView(menu, ventana(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE));
    }

    private void cerrarMenu() {
        quitar(menu);
        menu = null;
    }

    /* ---------- El panel ---------- */

    /** Contenedor del panel: si se toca afuera, le devuelve el teclado a la otra app; si se lo toca, lo recupera */
    private class Panel extends LinearLayout {
        Panel(Context c) {
            super(c);
            setOrientation(VERTICAL);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                enfocable(false);
                return true;
            }
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) enfocable(true);
            return super.dispatchTouchEvent(e);
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent e) {
            if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                if (e.getAction() == KeyEvent.ACTION_UP) js("atras()");
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        @Override
        public void onWindowFocusChanged(boolean si) {
            super.onWindowFocusChanged(si);
            js("Puente.foco(" + si + ")");
        }
    }

    private void enfocable(boolean si) {
        if (panel == null) return;
        int m = si ? mp.flags & ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE : mp.flags | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (m == mp.flags) return;
        mp.flags = m;
        vm.updateViewLayout(panel, mp);
    }

    @SuppressLint({ "SetJavaScriptEnabled", "ClickableViewAccessibility" })
    private void abrirPanel(String ruta) {
        if (panel != null) return;
        boolean oscuro = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (web == null) {
            web = new WebView(this);
            WebSettings s = web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setAllowContentAccess(false);
            s.setTextZoom(100);
            web.addJavascriptInterface(new Interfaz(), "LibretaNativa");
            web.loadUrl("file:///android_asset/public/index.html#panel");
        }
        if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web);   // recién cerrado y vuelto a abrir
        web.setBackgroundColor(oscuro ? 0xFF16151A : 0xFFF3F3F5);
        panel = new Panel(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(NEGRO);
        g.setCornerRadius(dp(16));
        panel.setBackground(g);
        panel.setClipToOutline(true);
        panel.setElevation(dp(8));

        LinearLayout barra = new LinearLayout(this);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.addView(new Dibujo(this, Dibujo.AGARRE, 0, 0xFFBDBAC8, "Arrastrar el panel"), new LinearLayout.LayoutParams(dp(44), dp(46)));
        TextView t = new TextView(this);
        t.setText("Libreta");
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(16);
        barra.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Dibujo mas = new Dibujo(this, Dibujo.AGRANDAR, 0, 0xFFFFFFFF, "Agrandar o achicar el panel");
        mas.setOnClickListener(v -> {
            grande = !grande;
            medir();
        });
        barra.addView(mas, new LinearLayout.LayoutParams(dp(48), dp(46)));
        Dibujo x = new Dibujo(this, Dibujo.CERRAR, 0, 0xFFFFFFFF, "Cerrar el panel");
        x.setOnClickListener(v -> cerrarPanel());
        barra.addView(x, new LinearLayout.LayoutParams(dp(48), dp(46)));
        barra.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            int px, py;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (grande) return true;
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    x0 = e.getRawX();
                    y0 = e.getRawY();
                    px = mp.x;
                    py = mp.y;
                } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    Point s = pantalla();
                    mp.x = Math.max(0, Math.min(s.x - mp.width, px + Math.round(e.getRawX() - x0)));
                    mp.y = Math.max(0, Math.min(s.y - dp(120), py + Math.round(e.getRawY() - y0)));
                    if (!escribiendo) panelY = mp.y;
                    vm.updateViewLayout(panel, mp);
                }
                return true;
            }
        });
        panel.addView(barra, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        panel.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        mp = ventana(1, 1, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
        mp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
        escribiendo = false;
        medidas();
        mp.x = (pantalla().x - mp.width) / 2;
        globo.setVisibility(View.GONE);
        vm.addView(panel, mp);
        web.onResume();
        web.requestFocus();
        pendiente = ruta;
        if (lista) entrar();
    }

    /** Con el teclado abierto el panel sube y se queda en la mitad de arriba, para que no lo tape */
    private void medidas() {
        Point s = pantalla();
        mp.width = grande ? s.x : Math.min(s.x - dp(16), dp(480));
        mp.height = escribiendo ? Math.round(s.y * (s.y > s.x ? 0.5f : 0.56f)) : grande ? s.y : Math.round(s.y * 0.62f);
        if (grande) mp.x = 0;
        else mp.x = Math.max(0, Math.min(mp.x, s.x - mp.width));
        mp.y = grande || escribiendo ? 0 : panelY >= 0 ? Math.min(panelY, s.y - dp(120)) : dp(40);
    }

    private void medir() {
        if (panel == null) return;
        medidas();
        if (!grande && mp.x == 0) mp.x = (pantalla().x - mp.width) / 2;
        vm.updateViewLayout(panel, mp);
    }

    private void entrar() {
        if (pendiente == null) return;
        js("entrar('" + pendiente + "')");
        pendiente = null;
    }

    private void cerrarPanel() {
        if (panel == null) return;
        js("volcar()");   // guarda lo último que se escribió
        Panel p = panel;
        panel = null;
        h.postDelayed(() -> {
            p.removeAllViews();
            quitar(p);
            if (panel == null && web != null) web.onPause();
        }, 60);
        p.setVisibility(View.GONE);
        if (globo != null) globo.setVisibility(View.VISIBLE);
    }

    private void js(String s) {
        if (web != null && lista) web.evaluateJavascript(s, null);
    }

    private void decir(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private class Interfaz {
        @JavascriptInterface
        public String llamar(String que, String datos) {
            switch (que) {
                case "lista-ya":
                    h.post(() -> {
                        lista = true;
                        js("Puente.foco(" + (panel != null && panel.hasWindowFocus()) + ")");
                        entrar();
                    });
                    return "{}";
                case "cerrar":
                    h.post(GloboServicio.this::cerrarPanel);
                    return "{}";
                case "escribiendo":
                    h.post(() -> {
                        boolean si = "true".equals(datos);
                        if (si == escribiendo) return;
                        escribiendo = si;
                        medir();
                    });
                    return "{}";
                case "avisar":
                    h.post(() -> decir(datos));
                    return "{}";
                default:
                    return Almacen.llamar(GloboServicio.this, que, datos);
            }
        }
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        cerrarMenu();
        if (globo != null) {
            ubicarGlobo();
            vm.updateViewLayout(globo, mg);
        }
        panelY = -1;
        medir();
    }

    @Override
    public void onDestroy() {
        actual = null;
        cerrarMenu();
        quitar(cesto);
        quitar(panel);
        quitar(globo);
        globo = null;
        panel = null;
        h.removeCallbacksAndMessages(null);
        if (web != null) {
            if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
