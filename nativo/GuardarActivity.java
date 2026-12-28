package uy.libretaflotante.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/** Guarda sin abrir la app: desde "Compartir" o desde el menú que aparece al seleccionar texto */
public class GuardarActivity extends Activity {
    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String aviso = "No había nada para guardar";
        try {
            Intent i = getIntent();
            boolean seleccion = Intent.ACTION_PROCESS_TEXT.equals(i.getAction());
            CharSequence t = i.getCharSequenceExtra(seleccion ? Intent.EXTRA_PROCESS_TEXT : Intent.EXTRA_TEXT);
            String asunto = i.getStringExtra(Intent.EXTRA_SUBJECT);
            Uri u = seleccion ? null : (Uri) i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null && "content".equals(u.getScheme()) && i.getType() != null && i.getType().startsWith("image/")) {
                Almacen.imagenDe(this, u, asunto == null ? "" : asunto);
                aviso = "Imagen guardada en la libreta";
            } else if (t != null && t.toString().trim().length() > 0) {
                Almacen.guardar(this, "", asunto == null ? "" : asunto, t.toString());
                aviso = "Guardado en la libreta";
            }
        } catch (Throwable e) {
            aviso = "No se pudo guardar";
        }
        Toast.makeText(getApplicationContext(), aviso, Toast.LENGTH_SHORT).show();
        finish();
    }
}
