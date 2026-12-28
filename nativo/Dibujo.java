package uy.libretaflotante.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Botón redondo con un ícono de líneas, dibujado sobre una grilla de 24 */
class Dibujo extends View {

    static final int LIBRETA = 0, GUARDAR = 1, NUEVA = 2, CERRAR = 3, AGRANDAR = 4, AGARRE = 5;

    private final int cual;
    private final int fondo;
    private final int tinta;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path t = new Path();

    Dibujo(Context c, int cual, int fondo, int tinta, String descripcion) {
        super(c);
        this.cual = cual;
        this.fondo = fondo;
        this.tinta = tinta;
        setContentDescription(descripcion);
        linea(cual);
    }

    private void traza(float... v) {
        t.moveTo(v[0], v[1]);
        for (int i = 2; i < v.length; i += 2) t.lineTo(v[i], v[i + 1]);
    }

    private void linea(int q) {
        if (q == LIBRETA) {
            traza(6, 3.5f, 18, 3.5f, 18, 20.5f, 6, 20.5f, 6, 3.5f);
            traza(9.5f, 8.5f, 14.5f, 8.5f);
            traza(9.5f, 12, 14.5f, 12);
            traza(9.5f, 15.5f, 12.5f, 15.5f);
        } else if (q == GUARDAR) {
            traza(12, 3.5f, 12, 14.5f);
            traza(7.5f, 10, 12, 14.5f, 16.5f, 10);
            traza(4.5f, 15, 4.5f, 20, 19.5f, 20, 19.5f, 15);
        } else if (q == NUEVA) {
            traza(12, 5, 12, 19);
            traza(5, 12, 19, 12);
        } else if (q == CERRAR) {
            traza(6, 6, 18, 18);
            traza(18, 6, 6, 18);
        } else if (q == AGRANDAR) {
            traza(14, 4.5f, 19.5f, 4.5f, 19.5f, 10);
            traza(10, 19.5f, 4.5f, 19.5f, 4.5f, 14);
            traza(19.5f, 4.5f, 13.5f, 10.5f);
            traza(4.5f, 19.5f, 10.5f, 13.5f);
        } else {
            traza(7, 10, 17, 10);
            traza(7, 14, 17, 14);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2f;
        if (fondo != 0) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(w / 2, h / 2, r, p);
            p.setColor(fondo);
            c.drawCircle(w / 2, h / 2, r * 0.92f, p);
        }
        float k = r * 2 * (fondo != 0 ? 0.52f : 0.6f) / 24f;
        c.save();
        c.translate(w / 2 - 12 * k, h / 2 - 12 * k);
        c.scale(k, k);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(tinta);
        c.drawPath(t, p);
        c.restore();
    }
}
