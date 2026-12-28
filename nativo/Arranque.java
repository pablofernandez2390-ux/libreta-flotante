package uy.libretaflotante.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/** Al prender el teléfono (o actualizar la app), vuelve a poner el globo si estaba activado */
public class Arranque extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        if (!Almacen.ajustes(c).getBoolean("globo", false) || !Settings.canDrawOverlays(c)) return;
        try {
            GloboServicio.encender(c);
        } catch (Throwable t) {
            // el teléfono no lo permite en este momento: se activa al abrir la app
        }
    }
}
