package uy.libretaflotante.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;

import androidx.activity.result.ActivityResult;
import androidx.core.content.FileProvider;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Lo que la app puede pedirle al teléfono: notas, globo, compartir y respaldo */
@CapacitorPlugin(name = "Libreta")
public class LibretaPlugin extends Plugin {

    @Override
    public void load() {
        // Si el globo estaba activado y el sistema lo cerró, vuelve al abrir la app
        try {
            Context c = getContext();
            if (Almacen.ajustes(c).getBoolean("globo", false) && Settings.canDrawOverlays(c) && !GloboServicio.activo()) GloboServicio.encender(c);
        } catch (Throwable t) {
            // se puede activar a mano
        }
    }

    @PluginMethod
    public void llamar(PluginCall call) {
        JSObject r = new JSObject();
        r.put("json", Almacen.llamar(getContext(), call.getString("que", ""), call.getString("datos", "")));
        call.resolve(r);
    }

    @PluginMethod
    public void avisar(PluginCall call) {
        getActivity().runOnUiThread(() -> Toast.makeText(getContext(), call.getString("texto", ""), Toast.LENGTH_SHORT).show());
        call.resolve();
    }

    @PluginMethod
    public void globo(PluginCall call) {
        Context c = getContext();
        try {
            if (Boolean.TRUE.equals(call.getBoolean("si", false))) {
                if (!Settings.canDrawOverlays(c)) {
                    call.reject("Primero falta el permiso para mostrarse sobre otras apps");
                    return;
                }
                GloboServicio.encender(c);
            } else {
                GloboServicio.apagar(c);
            }
            call.resolve();
        } catch (Throwable t) {
            call.reject("El teléfono no dejó mostrar el globo");
        }
    }

    @PluginMethod
    public void permiso(PluginCall call) {
        abrir(call, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getContext().getPackageName())));
    }

    @PluginMethod
    public void ajustesApp(PluginCall call) {
        abrir(call, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getContext().getPackageName())));
    }

    private void abrir(PluginCall call, Intent i) {
        try {
            getActivity().startActivity(i);
            call.resolve();
        } catch (Throwable t) {
            call.reject("No se pudo abrir. Buscá la app en los ajustes del teléfono.");
        }
    }

    @PluginMethod
    public void compartir(PluginCall call) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            String id = call.getString("imagen", "");
            if (id.isEmpty()) {
                i.setType("text/plain").putExtra(Intent.EXTRA_TEXT, call.getString("texto", ""));
            } else {
                conArchivo(i, Almacen.prestar(getContext(), id), "image/*");
            }
            abrir(call, Intent.createChooser(i, "Compartir"));
        } catch (Throwable t) {
            call.reject("No se pudo compartir");
        }
    }

    private void conArchivo(Intent i, Uri u, String tipo) {
        i.setType(tipo).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("", u));
    }

    /* ---------- Respaldo ---------- */

    private File ultimo() {
        return new File(getContext().getCacheDir(), "respaldo-libreta.zip");
    }

    @PluginMethod
    public void exportar(PluginCall call) {
        new Thread(() -> {
            try {
                File f = ultimo();
                int n;
                try (OutputStream o = new FileOutputStream(f)) {
                    n = Almacen.exportar(getContext(), o);
                }
                JSObject r = new JSObject();
                r.put("notas", n);
                String nombre = call.getString("nombre", "respaldo-libreta.zip");
                r.put("nombre", nombre);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put("_display_name", nombre);
                    v.put("mime_type", "application/zip");
                    v.put("relative_path", Environment.DIRECTORY_DOWNLOADS);
                    Uri u = getContext().getContentResolver().insert(Uri.parse("content://media/external/downloads"), v);
                    try (InputStream i = new FileInputStream(f); OutputStream o = getContext().getContentResolver().openOutputStream(u)) {
                        byte[] b = new byte[65536];
                        for (int k; (k = i.read(b)) > 0;) o.write(b, 0, k);
                    }
                    r.put("descargas", true);
                    Almacen.ajustes(getContext()).edit().putLong("respaldo", System.currentTimeMillis()).apply();
                } else {
                    r.put("descargas", false);
                }
                call.resolve(r);
            } catch (Throwable t) {
                call.reject("No se pudo hacer el respaldo: " + t.getMessage());
            }
        }).start();
    }

    @PluginMethod
    public void compartirRespaldo(PluginCall call) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            conArchivo(i, FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", ultimo()), "application/zip");
            abrir(call, Intent.createChooser(i, "Guardar el respaldo en…"));
        } catch (Throwable t) {
            call.reject("Primero exportá el respaldo");
        }
    }

    @PluginMethod
    public void importar(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try {
            startActivityForResult(call, i, "trasElegir");
        } catch (Throwable t) {
            call.reject("No hay una app para elegir archivos");
        }
    }

    @ActivityCallback
    private void trasElegir(PluginCall call, ActivityResult res) {
        if (call == null) return;
        if (res.getResultCode() != Activity.RESULT_OK || res.getData() == null || res.getData().getData() == null) {
            JSObject r = new JSObject();
            r.put("cancelado", true);
            call.resolve(r);
            return;
        }
        Uri u = res.getData().getData();
        new Thread(() -> {
            try (InputStream i = getContext().getContentResolver().openInputStream(u)) {
                JSONObject o = Almacen.importar(getContext(), i);
                JSObject r = new JSObject();
                r.put("nuevas", o.getInt("nuevas"));
                r.put("actualizadas", o.getInt("actualizadas"));
                r.put("total", o.getInt("total"));
                call.resolve(r);
            } catch (Throwable t) {
                call.reject(t.getMessage() == null ? "No se pudo leer ese archivo" : t.getMessage());
            }
        }).start();
    }
}
