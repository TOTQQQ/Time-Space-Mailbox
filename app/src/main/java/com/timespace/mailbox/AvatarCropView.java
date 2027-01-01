package com.timespace.mailbox;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/** 头像裁剪：固定 1:1 取景框，支持拖动与双指缩放，按当前取景区域导出正方形位图。 */
public final class AvatarCropView extends View {
    private final Matrix matrix = new Matrix();
    private final Matrix inverse = new Matrix();
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF frame = new RectF();
    private final Path mask = new Path();
    private Bitmap bitmap;
    private float minScale = 1f;
    private float currentScale = 1f;
    private float lastX, lastY;
    private boolean dragging;
    private ScaleGestureDetector zoom;

    public AvatarCropView(Context context) { this(context, null); }

    public AvatarCropView(Context context, AttributeSet attrs) {
        super(context, attrs);
        maskPaint.setColor(0xB3000000);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(context.getResources().getDisplayMetrics().density * 1.5f);
        ringPaint.setColor(0xFFF3CC9F);
        zoom = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                float target = currentScale * detector.getScaleFactor();
                target = Math.max(minScale, Math.min(minScale * 4f, target));
                float factor = target / currentScale;
                if (factor == 1f) return true;
                currentScale = target;
                matrix.postScale(factor, factor, frame.centerX(), frame.centerY());
                clamp();
                invalidate();
                return true;
            }
        });
    }

    void setBitmap(Bitmap value) {
        bitmap = value;
        requestLayout();
        invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        float side = Math.min(width, height) * 0.78f;
        float left = (width - side) / 2f;
        float top = (height - side) / 2f;
        frame.set(left, top, left + side, top + side);
        mask.reset();
        mask.setFillType(Path.FillType.EVEN_ODD);
        mask.addRect(0, 0, width, height, Path.Direction.CW);
        mask.addCircle(frame.centerX(), frame.centerY(), side / 2f, Path.Direction.CCW);
        fit();
    }

    private void fit() {
        if (bitmap == null || frame.isEmpty()) return;
        minScale = Math.max(frame.width() / bitmap.getWidth(), frame.height() / bitmap.getHeight());
        currentScale = minScale;
        matrix.reset();
        matrix.setScale(minScale, minScale);
        matrix.postTranslate(frame.centerX() - bitmap.getWidth() * minScale / 2f,
                frame.centerY() - bitmap.getHeight() * minScale / 2f);
        clamp();
        invalidate();
    }

    /** 保证取景框内始终有图，避免拖出黑边。 */
    private void clamp() {
        if (bitmap == null) return;
        float[] values = new float[9];
        matrix.getValues(values);
        float width = bitmap.getWidth() * values[Matrix.MSCALE_X];
        float height = bitmap.getHeight() * values[Matrix.MSCALE_Y];
        float x = values[Matrix.MTRANS_X];
        float y = values[Matrix.MTRANS_Y];
        float dx = 0, dy = 0;
        if (width <= frame.width()) dx = frame.centerX() - (x + width / 2f);
        else if (x > frame.left) dx = frame.left - x;
        else if (x + width < frame.right) dx = frame.right - x - width;
        if (height <= frame.height()) dy = frame.centerY() - (y + height / 2f);
        else if (y > frame.top) dy = frame.top - y;
        else if (y + height < frame.bottom) dy = frame.bottom - y - height;
        if (dx != 0 || dy != 0) matrix.postTranslate(dx, dy);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (bitmap == null) return false;
        zoom.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX();
                lastY = event.getY();
                dragging = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (dragging && !zoom.isInProgress()) {
                    matrix.postTranslate(event.getX() - lastX, event.getY() - lastY);
                    clamp();
                    invalidate();
                }
                lastX = event.getX();
                lastY = event.getY();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
            default:
                break;
        }
        return true;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmap == null) return;
        canvas.drawBitmap(bitmap, matrix, bitmapPaint);
        canvas.drawPath(mask, maskPaint);
        canvas.drawCircle(frame.centerX(), frame.centerY(), frame.width() / 2f, ringPaint);
    }

    /** 取景框对应的位图区域。 */
    Rect cropRect() {
        if (bitmap == null) return new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight());
        RectF target = new RectF(frame);
        matrix.invert(inverse);
        inverse.mapRect(target);
        int left = Math.max(0, Math.round(target.left));
        int top = Math.max(0, Math.round(target.top));
        int right = Math.min(bitmap.getWidth(), Math.round(target.right));
        int bottom = Math.min(bitmap.getHeight(), Math.round(target.bottom));
        int side = Math.min(right - left, bottom - top);
        if (side <= 0) return new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight());
        left = Math.min(left, bitmap.getWidth() - side);
        top = Math.min(top, bitmap.getHeight() - side);
        return new Rect(left, top, left + side, top + side);
    }
}
