package eu.neincoin.app.billing.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.math.BigDecimal;

import eu.neincoin.app.ThemeStore;

public final class YearDonutChartView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private BigDecimal profit = BigDecimal.ZERO;
    private BigDecimal receipts = BigDecimal.ZERO;
    private BigDecimal contributions = BigDecimal.ZERO;
    private String centerLabel = "";
    private String centerAmount = "";

    public YearDonutChartView(Context context) {
        super(context);
        paint.setStrokeCap(Paint.Cap.BUTT);
    }

    public void setData(BigDecimal profit, BigDecimal receipts, BigDecimal contributions,
                        String centerLabel, String centerAmount, String description) {
        this.profit = value(profit);
        this.receipts = value(receipts);
        this.contributions = value(contributions);
        this.centerLabel = centerLabel;
        this.centerAmount = centerAmount;
        setContentDescription(description);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        float size = Math.min(getWidth(), getHeight());
        float centerX = getWidth() / 2f;
        float centerY = getHeight() / 2f;
        float stroke = 30 * density;
        float radius = size / 2f - stroke;
        RectF ring = new RectF(centerX - radius, centerY - radius, centerX + radius, centerY + radius);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(Color.rgb(85, 91, 105));
        canvas.drawCircle(centerX, centerY, radius, paint);

        double positiveProfit = Math.max(0, profit.doubleValue());
        double receiptValue = Math.max(0, receipts.doubleValue());
        double contributionValue = Math.max(0, contributions.doubleValue());
        double total = positiveProfit + receiptValue + contributionValue;
        float start = -90;
        if (total > 0) {
            start = segment(canvas, ring, start, positiveProfit / total, Color.rgb(46, 160, 85));
            start = segment(canvas, ring, start, receiptValue / total, Color.rgb(218, 74, 74));
            segment(canvas, ring, start, contributionValue / total, Color.rgb(239, 149, 35));
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(android.graphics.Typeface.DEFAULT);
        paint.setTextSize(12 * scaledDensity);
        paint.setColor(ThemeStore.muted(getContext()));
        canvas.drawText(centerLabel, centerX, centerY - 4 * density, paint);
        paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        paint.setTextSize(16 * scaledDensity);
        paint.setColor(profit.signum() < 0 ? Color.rgb(218, 74, 74) : ThemeStore.text(getContext()));
        canvas.drawText(centerAmount, centerX, centerY + 18 * density, paint);
    }

    private float segment(Canvas canvas, RectF ring, float start, double fraction, int color) {
        if (fraction <= 0) return start;
        float sweep = (float) (fraction * 360);
        paint.setColor(color);
        canvas.drawArc(ring, start + 0.8f, Math.max(0.2f, sweep - 1.6f), false, paint);
        return start + sweep;
    }

    private static BigDecimal value(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
