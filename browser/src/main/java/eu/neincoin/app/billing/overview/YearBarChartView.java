package eu.neincoin.app.billing.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.math.BigDecimal;

import eu.neincoin.app.ThemeStore;

public final class YearBarChartView extends View {
    private static final int[] COLORS = {
            android.graphics.Color.rgb(46, 160, 85),
            android.graphics.Color.rgb(239, 149, 35),
            android.graphics.Color.rgb(218, 74, 74)
    };
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private BigDecimal[] values = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    private String[] amounts = {"", "", ""};
    private String[] labels = {"", "", ""};

    public YearBarChartView(Context context) {
        super(context);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(BigDecimal[] values, String[] amounts, String[] labels, String description) {
        if (values == null || values.length != 3) throw new IllegalArgumentException("Three values required");
        this.values = values.clone();
        this.amounts = amounts.clone();
        this.labels = labels.clone();
        setContentDescription(description);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        float width = getWidth();
        float height = getHeight();
        float top = 34 * density;
        float baseline = height - 30 * density;
        float column = width / 3f;
        double maximum = 0;
        for (BigDecimal value : values) maximum = Math.max(maximum, Math.max(0, value.doubleValue()));

        for (int index = 0; index < 3; index++) {
            float center = column * index + column / 2f;
            paint.setTextSize(11 * scaledDensity);
            paint.setColor(ThemeStore.text(getContext()));
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            canvas.drawText(amounts[index], center, 15 * density, paint);

            double value = Math.max(0, values[index].doubleValue());
            float barHeight = maximum <= 0 ? 0 : (float) ((baseline - top) * value / maximum);
            float barWidth = Math.min(66 * density, column * 0.58f);
            paint.setColor(COLORS[index]);
            RectF bar = new RectF(center - barWidth / 2f, baseline - barHeight,
                    center + barWidth / 2f, baseline);
            canvas.drawRoundRect(bar, 6 * density, 6 * density, paint);

            paint.setTextSize(12 * scaledDensity);
            paint.setTypeface(android.graphics.Typeface.DEFAULT);
            paint.setColor(index == 0 ? COLORS[0] : ThemeStore.muted(getContext()));
            canvas.drawText(labels[index], center, height - 9 * density, paint);
        }
    }
}
