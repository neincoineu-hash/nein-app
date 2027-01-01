package eu.neincoin.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.math.BigDecimal;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

final class NftPriceHistoryView extends View {
    private final ArrayList<NftPriceHistoryStore.Sample> samples = new ArrayList<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint point = new Paint(Paint.ANTI_ALIAS_FLAG);

    NftPriceHistoryView(Context context) {
        super(context);
        line.setColor(ThemeStore.accent(context));
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(AppUi.dp(context, 2));
        point.setColor(ThemeStore.accent(context));
        point.setStyle(Paint.Style.FILL);
        setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    void setSamples(List<NftPriceHistoryStore.Sample> values) {
        samples.clear();
        if (values != null) samples.addAll(values);
        updateDescription();
        invalidate();
    }

    private void updateDescription() {
        StringBuilder description = new StringBuilder();
        DateFormat dates = DateFormat.getDateInstance(DateFormat.MEDIUM);
        for (NftPriceHistoryStore.Sample sample : samples) {
            if (description.length() > 0) description.append('\n');
            description.append(dates.format(new Date(sample.timestamp))).append(": ")
                    .append(BigDecimal.valueOf(sample.floorLamports).movePointLeft(9)
                            .stripTrailingZeros().toPlainString()).append(" SOL");
        }
        setContentDescription(description.toString());
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (samples.isEmpty()) return;
        float left = getPaddingLeft();
        float top = getPaddingTop();
        float width = Math.max(1, getWidth() - getPaddingLeft() - getPaddingRight());
        float height = Math.max(1, getHeight() - getPaddingTop() - getPaddingBottom());
        long minimumTime = samples.get(0).timestamp;
        long maximumTime = samples.get(samples.size() - 1).timestamp;
        long minimumFloor = Long.MAX_VALUE;
        long maximumFloor = 0;
        for (NftPriceHistoryStore.Sample sample : samples) {
            minimumFloor = Math.min(minimumFloor, sample.floorLamports);
            maximumFloor = Math.max(maximumFloor, sample.floorLamports);
        }
        long floorRange = Math.max(1, maximumFloor - minimumFloor);
        long timeRange = Math.max(1, maximumTime - minimumTime);
        Path path = new Path();
        for (int index = 0; index < samples.size(); index++) {
            NftPriceHistoryStore.Sample sample = samples.get(index);
            float x = samples.size() == 1 ? left + width / 2
                    : left + width * (sample.timestamp - minimumTime) / timeRange;
            float y = top + height - height * (sample.floorLamports - minimumFloor) / floorRange;
            if (index == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
            canvas.drawCircle(x, y, AppUi.dp(getContext(), 3), point);
        }
        if (samples.size() > 1) canvas.drawPath(path, line);
    }
}
