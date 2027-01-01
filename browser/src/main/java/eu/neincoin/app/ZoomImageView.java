package eu.neincoin.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.appcompat.widget.AppCompatImageView;

public final class ZoomImageView extends AppCompatImageView {
    private final Matrix matrix = new Matrix();
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private float baseScale = 1f;
    private float scale = 1f;
    private float lastX;
    private float lastY;
    private OnZoomChangedListener listener;

    public ZoomImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.MATRIX);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                setZoom(scale * detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) { return true; }

            @Override public boolean onDoubleTap(MotionEvent event) {
                setZoom(scale > 1f ? 1f : 2f, event.getX(), event.getY());
                return true;
            }
        });
    }

    public void setOnZoomChangedListener(OnZoomChangedListener listener) {
        this.listener = listener;
        notifyZoom();
    }

    public int getZoomPercent() { return Math.round(scale * 100); }

    public void zoomBy(float factor) {
        setZoom(scale * factor, getWidth() / 2f, getHeight() / 2f);
    }

    private void setZoom(float requested, float focusX, float focusY) {
        float next = Math.max(1f, Math.min(6f, requested));
        float factor = next / scale;
        matrix.postScale(factor, factor, focusX, focusY);
        scale = next;
        clampMatrix();
        setImageMatrix(matrix);
        notifyZoom();
    }

    private void notifyZoom() {
        if (listener != null) listener.onZoomChanged(getZoomPercent());
    }

    @Override public void setImageBitmap(Bitmap bitmap) {
        super.setImageBitmap(bitmap);
        baseScale = 1f;
        scale = 1f;
        matrix.reset();
        setImageMatrix(matrix);
        post(this::resetMatrix);
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        post(this::resetMatrix);
    }

    private void resetMatrix() {
        Drawable drawable = getDrawable();
        if (drawable == null || getWidth() == 0 || getHeight() == 0
                || drawable.getIntrinsicWidth() <= 0 || drawable.getIntrinsicHeight() <= 0) return;
        baseScale = Math.min((float) getWidth() / drawable.getIntrinsicWidth(),
                (float) getHeight() / drawable.getIntrinsicHeight());
        if (baseScale <= 0 || Float.isNaN(baseScale) || Float.isInfinite(baseScale)) baseScale = 1f;
        scale = 1f;
        matrix.reset();
        matrix.postScale(baseScale, baseScale);
        matrix.postTranslate((getWidth() - drawable.getIntrinsicWidth() * baseScale) / 2,
                (getHeight() - drawable.getIntrinsicHeight() * baseScale) / 2);
        setImageMatrix(matrix);
        notifyZoom();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            lastX = event.getX();
            lastY = event.getY();
        } else if (action == MotionEvent.ACTION_POINTER_UP && event.getPointerCount() > 1) {
            int remaining = event.getActionIndex() == 0 ? 1 : 0;
            lastX = event.getX(remaining);
            lastY = event.getY(remaining);
        } else if (action == MotionEvent.ACTION_MOVE && !scaleDetector.isInProgress()) {
            if (event.getPointerCount() == 1 && scale > 1f) {
                matrix.postTranslate(event.getX() - lastX, event.getY() - lastY);
                clampMatrix();
                setImageMatrix(matrix);
            }
            lastX = event.getX();
            lastY = event.getY();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            getParent().requestDisallowInterceptTouchEvent(false);
            if (action == MotionEvent.ACTION_UP) performClick();
        }
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    private void clampMatrix() {
        float[] values = new float[9];
        matrix.getValues(values);
        Drawable drawable = getDrawable();
        if (drawable == null) return;
        float width = drawable.getIntrinsicWidth() * baseScale * scale;
        float height = drawable.getIntrinsicHeight() * baseScale * scale;
        values[Matrix.MTRANS_X] = boundedOffset(values[Matrix.MTRANS_X], width, getWidth());
        values[Matrix.MTRANS_Y] = boundedOffset(values[Matrix.MTRANS_Y], height, getHeight());
        matrix.setValues(values);
    }

    static float boundedScale(float current, float factor) {
        if (current <= 0 || Float.isNaN(current) || Float.isInfinite(current)) return 1f;
        float next = current * factor;
        if (Float.isNaN(next) || next <= 0) return current;
        return Math.max(1f, Math.min(6f, next));
    }

    static float boundedOffset(float proposed, float contentSize, float viewportSize) {
        if (contentSize <= viewportSize) return (viewportSize - contentSize) / 2;
        return Math.max(viewportSize - contentSize, Math.min(0, proposed));
    }

    public interface OnZoomChangedListener {
        void onZoomChanged(int percent);
    }
}
