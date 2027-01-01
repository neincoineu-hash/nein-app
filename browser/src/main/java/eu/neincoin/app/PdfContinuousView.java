package eu.neincoin.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PdfContinuousView extends View {
    private final Paint pagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint annotationPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect source = new Rect();
    private final RectF destination = new RectF();
    private final Path annotationPath = new Path();
    private final LinkedHashMap<Integer, Bitmap> pages = new LinkedHashMap<>(0, 0.75f, true);
    private final ArrayList<AnnotationStroke> annotationStrokes = new ArrayList<>();
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private final OverScroller flingScroller;
    private final int gap;
    private final int touchSlop;
    private Listener listener;
    private int pageCount;
    private int[] pageWidths = new int[0];
    private int[] pageHeights = new int[0];
    private long[] offsets = new long[0];
    private long[] heights = new long[0];
    private long totalHeight;
    private float contentWidth;
    private long scrollX;
    private long scrollY;
    private float scale = 1f;
    private float lastX;
    private float lastY;
    private float downX;
    private float downY;
    private int currentPage;
    private int pendingPage = -1;
    private int highlightedPage = -1;
    private boolean tapAllowed;
    private boolean multiTouch;
    private boolean pendingFitPage;
    private boolean nightMode;
    private boolean penMode;
    private int penColor = Color.rgb(255, 220, 0);
    private float penWidthRatio = 0.018f;
    private float penOpacity = 0.55f;
    private AnnotationStroke currentStroke;

    public PdfContinuousView(Context context, AttributeSet attrs) {
        super(context, attrs);
        gap = Math.round(12 * getResources().getDisplayMetrics().density);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        flingScroller = new OverScroller(context);
        setBackgroundColor(Color.rgb(70, 70, 70));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(2f, 2 * getResources().getDisplayMetrics().density));
        annotationPaint.setStyle(Paint.Style.STROKE);
        annotationPaint.setStrokeCap(Paint.Cap.ROUND);
        annotationPaint.setStrokeJoin(Paint.Join.ROUND);
        annotationPaint.setColor(Color.argb(170, 255, 220, 0));
        textPaint.setColor(Color.DKGRAY);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(16 * getResources().getDisplayMetrics().scaledDensity);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector detector) {
                abortFling();
                tapAllowed = false;
                currentStroke = null;
                return true;
            }

            @Override public boolean onScale(ScaleGestureDetector detector) {
                float next = boundedScale(scale * detector.getScaleFactor());
                if (next == scale) return true;
                float contentX = scrollX + detector.getFocusX();
                float contentY = scrollY + detector.getFocusY();
                float factor = next / scale;
                scale = next;
                rebuildLayout();
                scrollX = Math.round(contentX * factor - detector.getFocusX());
                scrollY = Math.round(contentY * factor - detector.getFocusY());
                clampScroll();
                notifyZoom();
                updateVisiblePages();
                invalidate();
                return true;
            }
        });
        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override public boolean onDoubleTap(MotionEvent event) {
                tapAllowed = false;
                if (!penMode) setZoom(scale > 1f ? 1f : 2f, event.getX(), event.getY());
                return true;
            }

            @Override public boolean onFling(MotionEvent first, MotionEvent second,
                                             float velocityX, float velocityY) {
                if (penMode || scaleDetector.isInProgress()) return false;
                startFling(velocityX, velocityY);
                return true;
            }
        });
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setDocument(int count) {
        abortFling();
        clearPages();
        annotationStrokes.clear();
        currentStroke = null;
        pageCount = Math.max(0, count);
        pageWidths = new int[pageCount];
        pageHeights = new int[pageCount];
        for (int i = 0; i < pageCount; i++) {
            pageWidths[i] = 612;
            pageHeights[i] = 792;
        }
        currentPage = 0;
        pendingPage = -1;
        highlightedPage = -1;
        scrollX = 0;
        scrollY = 0;
        scale = 1f;
        rebuildLayout();
        notifyZoom();
        updateVisiblePages();
        invalidate();
    }

    public void goToPage(int pageIndex) {
        abortFling();
        if (pageCount == 0) return;
        int target = Math.max(0, Math.min(pageCount - 1, pageIndex));
        if (target >= offsets.length) return;
        if (getWidth() <= 0) {
            pendingPage = target;
            currentPage = target;
            setContentDescription(getResources().getString(R.string.page, currentPage + 1, pageCount));
            return;
        }
        pendingPage = -1;
        scrollY = offsets[target];
        scrollX = 0;
        clampScroll();
        updateVisiblePages();
        invalidate();
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public int getZoomPercent() {
        return Math.round(scale * 100);
    }

    public void zoomBy(float factor) {
        setZoom(scale * factor, getWidth() / 2f, getHeight() / 2f);
    }

    public void resetZoom() {
        fitWidth();
    }

    public void fitWidth() {
        pendingFitPage = false;
        setZoom(1f, getWidth() / 2f, getHeight() / 2f);
    }

    public void fitPage() {
        if (pageCount == 0 || getWidth() <= 0 || getHeight() <= 0) {
            pendingFitPage = true;
            return;
        }
        pendingFitPage = false;
        float requested = getHeight() * pageWidths[0] / (float) (getWidth() * pageHeights[0]);
        setZoom(requested, getWidth() / 2f, getHeight() / 2f);
        scrollY = 0;
        clampScroll();
        updateVisiblePages();
        invalidate();
    }

    public void setNightMode(boolean enabled) {
        nightMode = enabled;
        setBackgroundColor(enabled ? Color.rgb(18, 18, 18) : Color.rgb(70, 70, 70));
        if (enabled) {
            ColorMatrix inversion = new ColorMatrix(new float[]{
                    -1, 0, 0, 0, 255,
                    0, -1, 0, 0, 255,
                    0, 0, -1, 0, 255,
                    0, 0, 0, 1, 0
            });
            pagePaint.setColorFilter(new ColorMatrixColorFilter(inversion));
        } else {
            pagePaint.setColorFilter(null);
        }
        invalidate();
    }

    public boolean isNightMode() {
        return nightMode;
    }

    public void setPenMode(boolean enabled) {
        if (penMode == enabled) return;
        abortFling();
        penMode = enabled;
        currentStroke = null;
        tapAllowed = false;
    }

    public boolean isPenMode() {
        return penMode;
    }

    public void setPenColor(int color) {
        penColor = color | 0xFF000000;
    }

    public int getPenColor() {
        return penColor;
    }

    public void setPenWidthRatio(float ratio) {
        if (Float.isNaN(ratio) || Float.isInfinite(ratio)) return;
        penWidthRatio = Math.max(0.001f, Math.min(0.2f, ratio));
    }

    public float getPenWidthRatio() {
        return penWidthRatio;
    }

    public void setPenOpacity(float opacity) {
        if (Float.isNaN(opacity) || Float.isInfinite(opacity)) return;
        penOpacity = Math.max(0.1f, Math.min(1f, opacity));
    }

    public float getPenOpacity() {
        return penOpacity;
    }

    public void undoLastAnnotation() {
        if (!annotationStrokes.isEmpty()) {
            annotationStrokes.remove(annotationStrokes.size() - 1);
            currentStroke = null;
            invalidate();
        }
    }

    public void clearCurrentPageAnnotations() {
        for (int index = annotationStrokes.size() - 1; index >= 0; index--) {
            if (annotationStrokes.get(index).pageIndex == currentPage) annotationStrokes.remove(index);
        }
        currentStroke = null;
        invalidate();
    }

    public List<PdfAnnotations.Stroke> getAnnotationStrokes() {
        List<PdfAnnotations.Stroke> result = new ArrayList<>();
        if (contentWidth <= 0) return result;
        for (AnnotationStroke stroke : annotationStrokes) {
            if (stroke.pageIndex < 0 || stroke.pageIndex >= offsets.length || heights[stroke.pageIndex] <= 0) continue;
            List<PdfAnnotations.Point> points = new ArrayList<>();
            for (ContentPoint point : stroke.points) {
                float xRatio = point.x / contentWidth;
                float yRatio = (point.y - offsets[stroke.pageIndex]) / heights[stroke.pageIndex];
                if (xRatio >= 0 && xRatio <= 1 && yRatio >= 0 && yRatio <= 1) {
                    points.add(new PdfAnnotations.Point(xRatio, yRatio));
                }
            }
            if (!points.isEmpty()) result.add(new PdfAnnotations.Stroke(stroke.pageIndex, points,
                    stroke.color, stroke.widthRatio, stroke.alpha));
        }
        return result;
    }

    private void beginAnnotation(MotionEvent event) {
        float x = scrollX + event.getX();
        float y = scrollY + event.getY();
        int page = annotationPage(x, y);
        currentStroke = null;
        if (page < 0) return;
        currentStroke = new AnnotationStroke(page, penColor, penWidthRatio, penOpacity);
        annotationStrokes.add(currentStroke);
        appendAnnotationPoint(event);
    }

    private void appendAnnotationPoint(MotionEvent event) {
        if (currentStroke == null) return;
        float x = scrollX + event.getX();
        float y = scrollY + event.getY();
        if (annotationPage(x, y) != currentStroke.pageIndex) return;
        List<ContentPoint> points = currentStroke.points;
        if (!points.isEmpty()) {
            ContentPoint previous = points.get(points.size() - 1);
            if (Math.abs(previous.x - x) + Math.abs(previous.y - y) < 0.5f) return;
        }
        points.add(new ContentPoint(x, y));
        invalidate();
    }

    private int annotationPage(float x, float y) {
        if (x < 0 || x > contentWidth) return -1;
        for (int index = 0; index < offsets.length; index++) {
            if (y >= offsets[index] && y <= offsets[index] + heights[index]) return index;
        }
        return -1;
    }

    private void setZoom(float requested, float focusX, float focusY) {
        abortFling();
        float next = boundedScale(requested);
        float factor = next / scale;
        float contentX = scrollX + focusX;
        float contentY = scrollY + focusY;
        scale = next;
        rebuildLayout();
        scrollX = Math.round(contentX * factor - focusX);
        scrollY = Math.round(contentY * factor - focusY);
        clampScroll();
        notifyZoom();
        updateVisiblePages();
        invalidate();
    }

    private static float boundedScale(float requested) {
        if (Float.isNaN(requested) || Float.isInfinite(requested) || requested <= 0) return 1f;
        return Math.max(0.1f, Math.min(6f, requested));
    }

    public boolean hasPage(int pageIndex) {
        return pages.containsKey(pageIndex);
    }

    public void setPageBitmap(int pageIndex, Bitmap bitmap) {
        if (bitmap == null || pageIndex < 0 || pageIndex >= pageCount) return;
        Bitmap previous = pages.remove(pageIndex);
        pages.put(pageIndex, bitmap);
        if (previous != null && previous != bitmap && !previous.isRecycled()) previous.recycle();
        pageWidths[pageIndex] = Math.max(1, bitmap.getWidth());
        pageHeights[pageIndex] = Math.max(1, bitmap.getHeight());
        trimCache();
        long anchorOffset = currentPage >= 0 && currentPage < offsets.length
                ? scrollY - offsets[currentPage] : 0;
        rebuildLayout();
        if (currentPage >= 0 && currentPage < offsets.length) {
            scrollY = offsets[currentPage] + anchorOffset;
        }
        clampScroll();
        updateVisiblePages();
        invalidate();
    }

    public void setHighlightedPage(int pageIndex) {
        highlightedPage = pageIndex;
        invalidate();
    }

    private void trimCache() {
        while (pages.size() > PdfPageWindow.MAX_RENDERED_PAGES) {
            Map.Entry<Integer, Bitmap> eldest = pages.entrySet().iterator().next();
            Bitmap removed = pages.remove(eldest.getKey());
            if (removed != null && !removed.isRecycled()) removed.recycle();
        }
    }

    public void clearPages() {
        for (Bitmap bitmap : pages.values()) if (!bitmap.isRecycled()) bitmap.recycle();
        pages.clear();
        invalidate();
    }

    private void rebuildLayout() {
        float previousWidth = contentWidth;
        long[] previousOffsets = offsets;
        long[] previousHeights = heights;
        if (getWidth() <= 0 || pageCount == 0) {
            offsets = new long[pageCount];
            heights = new long[pageCount];
            totalHeight = 0;
            return;
        }
        contentWidth = Math.max(1, getWidth()) * scale;
        offsets = new long[pageCount];
        heights = new long[pageCount];
        long y = 0;
        for (int i = 0; i < pageCount; i++) {
            offsets[i] = y;
            heights[i] = Math.max(1, Math.round(contentWidth * pageHeights[i] / pageWidths[i]));
            y += heights[i] + gap;
        }
        totalHeight = Math.max(0, y - gap);
        if (previousWidth <= 0 || previousOffsets.length != pageCount) return;
        for (AnnotationStroke stroke : annotationStrokes) {
            int page = stroke.pageIndex;
            if (page < 0 || page >= previousHeights.length || previousHeights[page] <= 0) continue;
            for (ContentPoint point : stroke.points) {
                float xRatio = point.x / previousWidth;
                float yRatio = (point.y - previousOffsets[page]) / previousHeights[page];
                point.x = xRatio * contentWidth;
                point.y = offsets[page] + yRatio * heights[page];
            }
        }
    }

    private void clampScroll() {
        scrollX = Math.max(0, Math.min(Math.max(0, Math.round(contentWidth) - getWidth()), scrollX));
        scrollY = Math.max(0, Math.min(Math.max(0, totalHeight - getHeight()), scrollY));
    }

    private void startFling(float velocityX, float velocityY) {
        abortFling();
        clampScroll();
        int maximumX = (int) Math.min(Integer.MAX_VALUE,
                Math.max(0L, (long) Math.ceil(contentWidth) - getWidth()));
        int maximumY = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, totalHeight - getHeight()));
        if (maximumX == 0 && maximumY == 0) return;
        int startX = (int) Math.min(Integer.MAX_VALUE, scrollX);
        int startY = (int) Math.min(Integer.MAX_VALUE, scrollY);
        flingScroller.fling(startX, startY, Math.round(-velocityX), Math.round(-velocityY),
                0, maximumX, 0, maximumY);
        postInvalidateOnAnimation();
    }

    private void abortFling() {
        flingScroller.abortAnimation();
    }

    private void updateVisiblePages() {
        if (pageCount == 0 || getHeight() <= 0) return;
        int first = PdfPageWindow.firstVisible(offsets, heights, scrollY, getHeight());
        int last = PdfPageWindow.lastVisible(offsets, heights, scrollY, getHeight());
        if (first < 0) return;
        if (currentPage != first) {
            currentPage = first;
            if (listener != null) listener.onPageChanged(first);
        }
        setContentDescription(getResources().getString(R.string.page, currentPage + 1, pageCount));
        if (listener != null) listener.onPagesNeeded(PdfPageWindow.renderWindow(first, last, pageCount));
    }

    private void notifyZoom() {
        if (listener != null) listener.onZoomChanged(getZoomPercent());
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        abortFling();
        if (pendingFitPage && width > 0 && height > 0) {
            fitPage();
            return;
        }
        rebuildLayout();
        if (pendingPage >= 0 && pendingPage < offsets.length) {
            scrollY = offsets[pendingPage];
            pendingPage = -1;
        }
        clampScroll();
        updateVisiblePages();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (pageCount == 0) return;
        int first = PdfPageWindow.firstVisible(offsets, heights, scrollY, getHeight());
        int last = PdfPageWindow.lastVisible(offsets, heights, scrollY, getHeight());
        if (first < 0) return;
        canvas.save();
        canvas.translate(-scrollX, -scrollY);
        for (int i = first; i <= last; i++) {
            destination.set(0, offsets[i], contentWidth, offsets[i] + heights[i]);
            pagePaint.setColor(Color.WHITE);
            canvas.drawRect(destination, pagePaint);
            Bitmap bitmap = pages.get(i);
            if (bitmap != null && !bitmap.isRecycled()) {
                source.set(0, 0, bitmap.getWidth(), bitmap.getHeight());
                canvas.drawBitmap(bitmap, source, destination, pagePaint);
            } else {
                textPaint.setColor(nightMode ? Color.LTGRAY : Color.DKGRAY);
                canvas.drawText(getResources().getString(R.string.page, i + 1, pageCount),
                        destination.centerX(), destination.centerY(), textPaint);
            }
            drawAnnotations(canvas, i);
            if (i == highlightedPage) {
                borderPaint.setColor(Color.rgb(255, 193, 7));
                canvas.drawRect(destination, borderPaint);
            }
        }
        canvas.restore();
    }

    private void drawAnnotations(Canvas canvas, int pageIndex) {
        canvas.save();
        canvas.clipRect(destination);
        for (AnnotationStroke stroke : annotationStrokes) {
            if (stroke.pageIndex != pageIndex || stroke.points.isEmpty()) continue;
            annotationPaint.setColor(stroke.color);
            annotationPaint.setAlpha(Math.round(stroke.alpha * 255));
            annotationPaint.setStrokeWidth(stroke.widthRatio * contentWidth);
            annotationPath.reset();
            ContentPoint first = stroke.points.get(0);
            if (stroke.points.size() == 1) {
                canvas.drawPoint(first.x, first.y, annotationPaint);
                continue;
            }
            annotationPath.moveTo(first.x, first.y);
            for (int index = 1; index < stroke.points.size(); index++) {
                ContentPoint point = stroke.points.get(index);
                annotationPath.lineTo(point.x, point.y);
            }
            canvas.drawPath(annotationPath, annotationPaint);
        }
        canvas.restore();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            abortFling();
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            lastX = downX = event.getX();
            lastY = downY = event.getY();
            tapAllowed = !penMode;
            multiTouch = false;
            if (penMode) beginAnnotation(event);
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            multiTouch = true;
            tapAllowed = false;
            currentStroke = null;
        } else if (action == MotionEvent.ACTION_POINTER_UP && event.getPointerCount() > 1) {
            int remaining = event.getActionIndex() == 0 ? 1 : 0;
            lastX = event.getX(remaining);
            lastY = event.getY(remaining);
        } else if (action == MotionEvent.ACTION_MOVE && !scaleDetector.isInProgress()
                && event.getPointerCount() == 1) {
            if (penMode) {
                appendAnnotationPoint(event);
            } else {
                float deltaX = event.getX() - downX;
                float deltaY = event.getY() - downY;
                if (deltaX * deltaX + deltaY * deltaY > touchSlop * touchSlop) tapAllowed = false;
                scrollX -= Math.round(event.getX() - lastX);
                scrollY -= Math.round(event.getY() - lastY);
                clampScroll();
                updateVisiblePages();
                invalidate();
            }
            lastX = event.getX();
            lastY = event.getY();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (action == MotionEvent.ACTION_CANCEL) abortFling();
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            if (!penMode && action == MotionEvent.ACTION_UP && tapAllowed && !multiTouch
                    && !scaleDetector.isInProgress()) performClick();
            currentStroke = null;
            tapAllowed = false;
        }
        return true;
    }

    @Override public void computeScroll() {
        if (!flingScroller.computeScrollOffset()) return;
        scrollX = flingScroller.getCurrX();
        scrollY = flingScroller.getCurrY();
        clampScroll();
        updateVisiblePages();
        invalidate();
        postInvalidateOnAnimation();
    }

    @Override public boolean performClick() {
        super.performClick();
        if (listener != null) listener.onDocumentTap();
        return true;
    }

    private static final class AnnotationStroke {
        final int pageIndex;
        final int color;
        final float widthRatio;
        final float alpha;
        final List<ContentPoint> points = new ArrayList<>();

        AnnotationStroke(int pageIndex, int color, float widthRatio, float alpha) {
            this.pageIndex = pageIndex;
            this.color = color;
            this.widthRatio = widthRatio;
            this.alpha = alpha;
        }
    }

    private static final class ContentPoint {
        float x;
        float y;

        ContentPoint(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    public interface Listener {
        void onPagesNeeded(int[] pageIndices);
        void onPageChanged(int pageIndex);
        void onZoomChanged(int percent);
        void onDocumentTap();
    }
}
