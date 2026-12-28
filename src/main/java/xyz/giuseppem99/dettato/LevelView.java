package xyz.giuseppem99.dettato;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.View;

/** Ultimi livelli del microfono, dal più vecchio al più recente. */
public final class LevelView extends View {
    private static final int BARS = 16;
    private final float[] levels = new float[BARS];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    // Vettore circolare: next è la posizione del livello più vecchio, il prossimo da sovrascrivere.
    private int next;

    public LevelView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(context.getColor(R.color.accent));
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    /** @param level da 0 a 1 */
    void push(float level) {
        levels[next] = level;
        next = (next + 1) % BARS;
        invalidate();
    }

    void clear() {
        java.util.Arrays.fill(levels, 0);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float step = getWidth() / (float)BARS, width = step / 2, middle = getHeight() / 2f;
        paint.setStrokeWidth(width);
        for (int i = 0; i < BARS; i++) {
            float x = step * (i + .5f);
            // Un tratto quasi nullo resta visibile come punto.
            float half = Math.max(.1f, levels[(next + i) % BARS] * (middle - width / 2));
            canvas.drawLine(x, middle - half, x, middle + half, paint);
        }
    }
}
