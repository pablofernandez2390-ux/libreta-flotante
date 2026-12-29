package uy.libretaflotante.app;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.Settings;
import android.util.Base64;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Las notas, guardadas dentro de la app: un índice (notas.json) y un archivo por nota (.txt o imagen).
 * La usan por igual la app, el panel flotante y el menú "Compartir".
 */
final class Almacen {

    private static final int TOPE = 40 * 1024 * 1024;   // por imagen
    private static final String ARCHIVO = "[a-z0-9]{4,40}\\.(txt|png|jpg|gif|webp)";
    private static int contador = 0;

    private Almacen() {}

    /** Única puerta de entrada desde la interfaz: recibe y devuelve JSON */
    static String llamar(Context c, String que, String datos) {
        try {
            JSONObject d = datos == null || datos.isEmpty() ? new JSONObject() : new JSONObject(datos);
            JSONObject r;
            switch (que) {
                case "lista": r = new JSONObject().put("notas", indice(c)); break;
                case "leer": r = new JSONObject().put("texto", texto(c, nota(indice(c), d.getString("id")))); break;
                case "guardar": r = guardar(c, d.optString("id", ""), d.optString("titulo", ""), d.optString("texto", ""), d.optString("descripcion", "")); break;
                case "titular":
                    cambiar(c, d.getString("id"), "descripcion", breve(d.optString("descripcion", "")));
                    r = cambiar(c, d.getString("id"), "titulo", limpio(d.optString("titulo", "")));
                    break;
                case "fijar": r = cambiar(c, d.getString("id"), "fijada", d.getBoolean("si")); break;
                case "borrar": r = borrar(c, d.getString("id")); break;
                case "buscar": r = buscar(c, d.optString("q", "")); break;
                case "imagen": r = vista(c, d.getString("id"), d.optInt("max", 240)); break;
                case "agregarImagen": r = imagen(c, Base64.decode(d.getString("datos"), Base64.DEFAULT), d.optString("titulo", "")); break;
                case "copiar": r = copiar(c, d); break;
                case "portapapeles": r = pegar(c); break;
                case "estado": r = estado(c); break;
                default: throw new IllegalArgumentException("No existe: " + que);
            }
            return r.toString();
        } catch (Throwable t) {
            try {
                return new JSONObject().put("error", t.getMessage() == null ? "Algo no funcionó" : t.getMessage()).toString();
            } catch (Exception e) {
                return "{\"error\":\"Algo no funcionó\"}";
            }
        }
    }

    static SharedPreferences ajustes(Context c) {
        return c.getSharedPreferences("libreta", Context.MODE_PRIVATE);
    }

    /* ---------- Archivos ---------- */

    private static File carpeta(Context c) {
        File f = new File(c.getFilesDir(), "libreta");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    /** Escribe aparte y recién después reemplaza: si se corta a la mitad, queda la versión anterior */
    private static void escribir(File f, byte[] b) throws IOException {
        File t = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(t)) {
            o.write(b);
            o.getFD().sync();
        }
        if (!t.renameTo(f)) throw new IOException("No se pudo guardar");
    }

    private static byte[] todo(InputStream i, int tope) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[32768];
        for (int n; (n = i.read(b)) > 0;) {
            o.write(b, 0, n);
            if (o.size() > tope) throw new IOException("El archivo es demasiado grande");
        }
        return o.toByteArray();
    }

    private static byte[] bytes(File f) throws IOException {
        try (InputStream i = new FileInputStream(f)) {
            return todo(i, Integer.MAX_VALUE - 1);
        }
    }

    private static synchronized JSONArray indice(Context c) throws Exception {
        File f = new File(carpeta(c), "notas.json");
        return f.exists() ? new JSONArray(new String(bytes(f), StandardCharsets.UTF_8)) : new JSONArray();
    }

    private static void grabar(Context c, JSONArray a) throws IOException {
        escribir(new File(carpeta(c), "notas.json"), a.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static JSONObject nota(JSONArray a, String id) throws Exception {
        for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).getString("id").equals(id)) return a.getJSONObject(i);
        throw new IOException("Esa nota ya no está");
    }

    private static File archivo(Context c, JSONObject n) throws Exception {
        String f = n.getString("archivo");
        if (!f.matches(ARCHIVO)) throw new IOException("Nombre de archivo no válido");
        return new File(carpeta(c), f);
    }

    private static String texto(Context c, JSONObject n) throws Exception {
        if (!"texto".equals(n.getString("tipo"))) return "";
        return new String(bytes(archivo(c, n)), StandardCharsets.UTF_8);
    }

    private static String limpio(String t) {
        String s = t.replaceAll("\\s+", " ").trim();
        return s.length() > 120 ? s.substring(0, 120) : s;
    }

    /** La descripción va en el índice, aparte del texto: al copiar la nota no se copia */
    private static String breve(String t) {
        String s = t.replaceAll("\\s+", " ").trim();
        return s.length() > 300 ? s.substring(0, 300) : s;
    }

    private static String nuevoId() {
        return Long.toString(System.currentTimeMillis(), 36) + Integer.toString(1000 + (contador++ % 9000), 36);
    }

    private static String inicio(String t) {
        String s = t.trim();
        return s.length() > 160 ? s.substring(0, 160) : s;
    }

    /* ---------- Notas ---------- */

    static JSONObject guardar(Context c, String id, String titulo, String texto) throws Exception {
        return guardar(c, id, titulo, texto, "");
    }

    static synchronized JSONObject guardar(Context c, String id, String titulo, String texto, String descripcion) throws Exception {
        JSONArray a = indice(c);
        JSONObject n;
        long ahora = System.currentTimeMillis();
        if (id.isEmpty()) {
            String nuevo = nuevoId();
            n = new JSONObject().put("id", nuevo).put("tipo", "texto").put("archivo", nuevo + ".txt").put("fijada", false).put("creada", ahora);
            a.put(n);
        } else {
            n = nota(a, id);
        }
        if ("texto".equals(n.getString("tipo"))) {
            escribir(archivo(c, n), texto.getBytes(StandardCharsets.UTF_8));
            n.put("inicio", inicio(texto));
        }
        n.put("titulo", limpio(titulo)).put("descripcion", breve(descripcion)).put("cambiada", ahora);
        grabar(c, a);
        return n;
    }

    private static synchronized JSONObject cambiar(Context c, String id, String campo, Object valor) throws Exception {
        JSONArray a = indice(c);
        JSONObject n = nota(a, id).put(campo, valor).put("cambiada", System.currentTimeMillis());
        grabar(c, a);
        return n;
    }

    private static synchronized JSONObject borrar(Context c, String id) throws Exception {
        JSONArray a = indice(c), queda = new JSONArray();
        File f = null;
        for (int i = 0; i < a.length(); i++) {
            JSONObject n = a.getJSONObject(i);
            if (n.getString("id").equals(id)) f = archivo(c, n);
            else queda.put(n);
        }
        grabar(c, queda);
        if (f != null) f.delete();
        return new JSONObject();
    }

    private static String plano(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private static JSONObject buscar(Context c, String q) throws Exception {
        String[] p = plano(q).trim().split("\\s+");
        JSONArray a = indice(c), r = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject n = a.getJSONObject(i);
            String s = plano(n.optString("titulo") + "\n" + n.optString("descripcion") + "\n" + texto(c, n));
            boolean va = true;
            for (String w : p) va = va && s.contains(w);
            if (va) r.put(n.getString("id"));
        }
        return new JSONObject().put("ids", r);
    }

    /* ---------- Imágenes ---------- */

    private static String extension(byte[] b) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        String m = o.outMimeType == null ? "" : o.outMimeType;
        return m.equals("image/png") ? "png" : m.equals("image/jpeg") ? "jpg" : m.equals("image/gif") ? "gif" : m.equals("image/webp") ? "webp" : null;
    }

    static synchronized JSONObject imagen(Context c, byte[] b, String titulo) throws Exception {
        String e = extension(b);
        if (e == null) throw new IOException("Ese tipo de imagen no se puede guardar");
        if (b.length > TOPE) throw new IOException("La imagen es demasiado grande");
        String id = nuevoId();
        long ahora = System.currentTimeMillis();
        JSONObject n = new JSONObject().put("id", id).put("tipo", "imagen").put("archivo", id + "." + e).put("fijada", false)
            .put("creada", ahora).put("cambiada", ahora).put("titulo", limpio(titulo)).put("inicio", "");
        escribir(archivo(c, n), b);
        JSONArray a = indice(c);
        a.put(n);
        grabar(c, a);
        return n;
    }

    static JSONObject imagenDe(Context c, Uri u, String titulo) throws Exception {
        try (InputStream i = c.getContentResolver().openInputStream(u)) {
            if (i == null) throw new IOException("No se pudo leer la imagen");
            return imagen(c, todo(i, TOPE), titulo);
        }
    }

    /** Una versión achicada para mostrar en pantalla */
    private static JSONObject vista(Context c, String id, int max) throws Exception {
        String f = archivo(c, nota(indice(c), id)).getPath();
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f, o);
        int ancho = o.outWidth, alto = o.outHeight, k = 1;
        while (Math.max(ancho, alto) / (k * 2) >= max) k *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = k;
        Bitmap b = BitmapFactory.decodeFile(f, o);
        if (b == null) throw new IOException("No se pudo abrir la imagen");
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        boolean alfa = b.hasAlpha();
        b.compress(alfa ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 85, s);
        b.recycle();
        return new JSONObject().put("ancho", ancho).put("alto", alto).put("datos", "data:image/" + (alfa ? "png" : "jpeg") + ";base64," + Base64.encodeToString(s.toByteArray(), Base64.NO_WRAP));
    }

    /** Copia prestada para que otra app pueda leer la imagen */
    static Uri prestar(Context c, String id) throws Exception {
        File o = archivo(c, nota(indice(c), id)), dir = new File(c.getCacheDir(), "prestadas");
        dir.mkdirs();
        File d = new File(dir, o.getName());
        escribir(d, bytes(o));
        return FileProvider.getUriForFile(c, c.getPackageName() + ".fileprovider", d);
    }

    /* ---------- Portapapeles ---------- */

    private static ClipboardManager portapapeles(Context c) {
        return (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
    }

    private static JSONObject copiar(Context c, JSONObject d) throws Exception {
        ClipData k;
        if (d.has("texto")) {
            k = ClipData.newPlainText("Libreta", d.getString("texto"));
        } else {
            JSONObject n = nota(indice(c), d.getString("id"));
            k = "imagen".equals(n.getString("tipo"))
                ? ClipData.newUri(c.getContentResolver(), "Libreta", prestar(c, n.getString("id")))
                : ClipData.newPlainText("Libreta", texto(c, n));
        }
        try {
            portapapeles(c).setPrimaryClip(k);
        } catch (RuntimeException e) {
            throw new IOException("Es demasiado largo para el portapapeles de Android. Copialo por partes.");
        }
        return new JSONObject();
    }

    private static JSONObject pegar(Context c) throws Exception {
        ClipData k = portapapeles(c).getPrimaryClip();
        JSONObject r = new JSONObject();
        if (k == null || k.getItemCount() == 0) return r.put("tipo", "nada");
        ClipDescription d = k.getDescription();
        boolean delicado = d != null && d.getExtras() != null && d.getExtras().getBoolean("android.content.extra.IS_SENSITIVE", false);
        Uri u = k.getItemAt(0).getUri();
        if (u != null && ContentResolver.SCHEME_CONTENT.equals(u.getScheme())) {
            String m = c.getContentResolver().getType(u);
            if ((m != null && m.startsWith("image/")) || (d != null && d.hasMimeType("image/*"))) return r.put("tipo", "imagen").put("nota", imagenDe(c, u, ""));
        }
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < k.getItemCount(); i++) {
            CharSequence t = k.getItemAt(i).coerceToText(c);
            if (t != null && t.length() > 0) s.append(s.length() > 0 ? "\n" : "").append(t);
        }
        if (s.length() == 0) return r.put("tipo", "nada");
        return r.put("tipo", "texto").put("texto", s.toString()).put("delicado", delicado);
    }

    private static JSONObject estado(Context c) throws Exception {
        boolean oscuro = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return new JSONObject().put("oscuro", oscuro).put("permiso", Settings.canDrawOverlays(c)).put("globo", GloboServicio.activo())
            .put("respaldo", ajustes(c).getLong("respaldo", 0));
    }

    /* ---------- Respaldo: un .zip con el índice y todos los archivos ---------- */

    static synchronized int exportar(Context c, OutputStream s) throws Exception {
        JSONArray a = indice(c);
        try (ZipOutputStream z = new ZipOutputStream(s)) {
            z.putNextEntry(new ZipEntry("notas.json"));
            z.write(new JSONObject().put("app", "libreta-flotante").put("version", 1).put("notas", a).toString(1).getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
            for (int i = 0; i < a.length(); i++) {
                File f = archivo(c, a.getJSONObject(i));
                z.putNextEntry(new ZipEntry(f.getName()));
                z.write(bytes(f));
                z.closeEntry();
            }
        }
        return a.length();
    }

    /** Suma lo del respaldo a lo que ya hay. No borra nada; si una nota está en los dos lados, queda la más nueva. */
    static synchronized JSONObject importar(Context c, InputStream s) throws Exception {
        File espera = new File(c.getCacheDir(), "importar");
        vaciar(espera);
        espera.mkdirs();
        try {
            JSONArray vienen = null;
            Map<String, File> f = new HashMap<>();
            try (ZipInputStream z = new ZipInputStream(s)) {
                for (ZipEntry e; (e = z.getNextEntry()) != null;) {
                    if (e.getName().equals("notas.json")) {
                        JSONObject o = new JSONObject(new String(todo(z, TOPE), StandardCharsets.UTF_8));
                        if ("libreta-flotante".equals(o.optString("app"))) vienen = o.getJSONArray("notas");
                    } else if (e.getName().matches(ARCHIVO)) {
                        File d = new File(espera, e.getName());
                        escribir(d, todo(z, TOPE));
                        f.put(e.getName(), d);
                    }
                }
            }
            if (vienen == null) throw new IOException("Ese archivo no es un respaldo de Libreta flotante");
            JSONArray a = indice(c);
            int nuevas = 0, puestas = 0;
            for (int i = 0; i < vienen.length(); i++) {
                JSONObject v = vienen.getJSONObject(i), mia = null;
                String nombre = v.getString("archivo"), tipo = v.getString("tipo");
                if (!f.containsKey(nombre) || !nombre.equals(v.getString("id") + nombre.substring(nombre.indexOf('.'))) || nombre.endsWith(".txt") != "texto".equals(tipo)) continue;
                for (int j = 0; j < a.length(); j++) if (a.getJSONObject(j).getString("id").equals(v.getString("id"))) mia = a.getJSONObject(j);
                String cuenta = breve(v.optString("descripcion"));
                if (mia != null && mia.optLong("cambiada") >= v.optLong("cambiada")) {
                    // La tuya es más nueva y queda como está; solo se completa la descripción si no tenía
                    if (mia.optString("descripcion").isEmpty() && !cuenta.isEmpty()) {
                        mia.put("descripcion", cuenta);
                        puestas++;
                    }
                    continue;
                }
                escribir(new File(carpeta(c), nombre), bytes(f.get(nombre)));
                JSONObject n = mia == null ? new JSONObject() : mia;
                n.put("id", v.getString("id")).put("tipo", tipo).put("archivo", nombre).put("titulo", limpio(v.optString("titulo"))).put("descripcion", cuenta).put("inicio", inicio(v.optString("inicio")))
                    .put("fijada", v.optBoolean("fijada")).put("creada", v.optLong("creada")).put("cambiada", v.optLong("cambiada"));
                if (mia == null) {
                    a.put(n);
                    nuevas++;
                } else {
                    puestas++;
                }
            }
            grabar(c, a);
            return new JSONObject().put("nuevas", nuevas).put("actualizadas", puestas).put("total", vienen.length());
        } finally {
            vaciar(espera);
        }
    }

    private static void vaciar(File d) {
        File[] l = d.listFiles();
        if (l != null) for (File f : l) f.delete();
    }
}
