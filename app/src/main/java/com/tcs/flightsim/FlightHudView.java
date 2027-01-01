package com.tcs.flightsim;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Canvas-drawn flight HUD and multi-touch control surface. */
public final class FlightHudView extends View {
    public interface Listener {
        void onControlsChanged(float roll, float pitch, float throttle);
        void onGearPressed();
        void onCameraPressed();
        void onResetPressed();
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private Listener listener;

    private float rollInput;
    private float pitchInput;
    private float throttle = 0.45f;
    private float speedKmh;
    private float altitudeMeters;
    private float verticalSpeed;
    private float heading;
    private float pitchAngle;
    private float rollAngle;
    private boolean gearDown = true;
    private boolean wideCamera;

    private int joystickPointer = -1;
    private int throttlePointer = -1;
    private float joystickX;
    private float joystickY;
    private float joystickRadius;

    public FlightHudView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setFocusable(true);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setTelemetry(float speed, float altitude, float vertical, float headingValue,
                             float pitch, float roll, float throttleValue,
                             boolean gearIsDown, boolean cameraIsWide) {
        speedKmh = speed;
        altitudeMeters = altitude;
        verticalSpeed = vertical;
        heading = headingValue;
        pitchAngle = pitch;
        rollAngle = roll;
        throttle = throttleValue;
        gearDown = gearIsDown;
        wideCamera = cameraIsWide;
        postInvalidateOnAnimation();
    }

    public float getThrottle() {
        return throttle;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        drawPanel(canvas, 18f * density, 16f * density,
                Math.min(w * 0.48f, 330f * density), 104f * density);
        drawPanel(canvas, w - 154f * density, 16f * density, w - 18f * density,
                104f * density);

        text(canvas, "TCS  //  MIG-25PD", 30f * density, 39f * density, 13f * density, true);
        text(canvas, "FLIGHT SYSTEMS  •  LIVE", 30f * density, 59f * density, 9f * density, false);
        text(canvas, String.format(java.util.Locale.US, "SPD  %04.0f km/h", speedKmh),
                30f * density, 84f * density, 15f * density, true);
        text(canvas, String.format(java.util.Locale.US, "ALT  %05.0f m", altitudeMeters),
                174f * density, 84f * density, 13f * density, true);

        float rightX = w - 141f * density;
        text(canvas, String.format(java.util.Locale.US, "HDG  %03.0f°", heading),
                rightX, 42f * density, 12f * density, true);
        text(canvas, String.format(java.util.Locale.US, "V/S  %+04.1f m/s", verticalSpeed),
                rightX, 64f * density, 11f * density, true);
        text(canvas, String.format(java.util.Locale.US, "PITCH %+03.0f°  BANK %+03.0f°",
                pitchAngle, rollAngle), rightX, 86f * density, 9f * density, false);

        drawButton(canvas, w * 0.66f, 16f * density, w * 0.76f, 58f * density,
                wideCamera ? "WIDE" : "CAM", false);
        drawButton(canvas, w * 0.775f, 16f * density, w * 0.875f, 58f * density,
                gearDown ? "GEAR DN" : "GEAR UP", gearDown);
        drawButton(canvas, w * 0.89f, 16f * density, w * 0.985f, 58f * density,
                "RESET", false);

        // Artificial horizon / attitude reference.
        float cx = w * 0.50f;
        float cy = h * 0.48f;
        paint.setColor(0x5539D4E8);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f * density);
        canvas.drawCircle(cx, cy, 42f * density, paint);
        canvas.drawLine(cx - 62f * density, cy, cx - 18f * density, cy, paint);
        canvas.drawLine(cx + 18f * density, cy, cx + 62f * density, cy, paint);
        canvas.drawLine(cx, cy - 56f * density, cx, cy - 28f * density, paint);
        paint.setStyle(Paint.Style.FILL);

        // Left virtual stick.
        float stickX = w * 0.17f;
        float stickY = h * 0.77f;
        joystickRadius = Math.min(w, h) * 0.105f;
        paint.setColor(0x3321D5F2);
        canvas.drawCircle(stickX, stickY, joystickRadius * 1.35f, paint);
        paint.setColor(0xAA0B1B2A);
        canvas.drawCircle(stickX, stickY, joystickRadius, paint);
        paint.setColor(0xCC4CDDF5);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f * density);
        canvas.drawCircle(stickX, stickY, joystickRadius, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFB8F5FF);
        canvas.drawCircle(stickX + joystickX * joystickRadius * 0.72f,
                stickY + joystickY * joystickRadius * 0.72f, 13f * density, paint);
        text(canvas, "FLIGHT STICK", stickX - 42f * density,
                stickY + joystickRadius * 1.62f, 9f * density, true);

        // Throttle track at the far right.
        float trackX = w * 0.91f;
        float trackTop = h * 0.42f;
        float trackBottom = h * 0.88f;
        rect.set(trackX - 9f * density, trackTop, trackX + 9f * density, trackBottom);
        paint.setColor(0xAA0B1B2A);
        canvas.drawRoundRect(rect, 9f * density, 9f * density, paint);
        rect.set(trackX - 4f * density,
                trackTop + (1f - throttle) * (trackBottom - trackTop),
                trackX + 4f * density, trackBottom);
        paint.setColor(0xFF45D8F2);
        canvas.drawRoundRect(rect, 4f * density, 4f * density, paint);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(trackX, trackBottom - throttle * (trackBottom - trackTop),
                12f * density, paint);
        text(canvas, "THR", trackX - 16f * density, trackTop - 12f * density,
                9f * density, true);
        text(canvas, String.format(java.util.Locale.US, "%02.0f%%", throttle * 100f),
                trackX - 20f * density, trackBottom + 22f * density,
                10f * density, true);

        text(canvas, "TOUCH LEFT: PITCH / ROLL", 20f * density,
                h - 14f * density, 8f * density, false);
        text(canvas, "TOUCH RIGHT: THROTTLE", w - 186f * density,
                h - 14f * density, 8f * density, false);
    }

    private void drawPanel(Canvas canvas, float left, float top, float right, float bottom) {
        rect.set(left, top, right, bottom);
        paint.setColor(0xB20A1725);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(rect, 12f * density, 12f * density, paint);
        paint.setColor(0x8847DDF4);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * density);
        canvas.drawRoundRect(rect, 12f * density, 12f * density, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawButton(Canvas canvas, float left, float top, float right, float bottom,
                            String label, boolean active) {
        rect.set(left, top, right, bottom);
        paint.setColor(active ? 0xCC176A79 : 0xB20A1725);
        canvas.drawRoundRect(rect, 9f * density, 9f * density, paint);
        paint.setColor(0xAA58D9EF);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * density);
        canvas.drawRoundRect(rect, 9f * density, 9f * density, paint);
        paint.setStyle(Paint.Style.FILL);
        text(canvas, label, left + 8f * density, top + 26f * density,
                9f * density, true);
    }

    private void text(Canvas canvas, String value, float x, float y, float size, boolean strong) {
        paint.setColor(strong ? 0xFFF2FBFF : 0xFF82AFC0);
        paint.setTextSize(size);
        paint.setFakeBoldText(strong);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawText(value, x, y, paint);
        paint.setFakeBoldText(false);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int index = event.getActionIndex();

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int id = event.getPointerId(index);
            float x = event.getX(index);
            float y = event.getY(index);
            float w = getWidth();
            float h = getHeight();

            if (y < 76f * density && x > w * 0.64f) {
                if (x < w * 0.77f) {
                    if (listener != null) listener.onCameraPressed();
                } else if (x < w * 0.885f) {
                    if (listener != null) listener.onGearPressed();
                } else {
                    if (listener != null) listener.onResetPressed();
                }
            } else if (x < w * 0.43f && y > h * 0.48f && joystickPointer == -1) {
                joystickPointer = id;
                updateJoystick(x, y);
            } else if (x > w * 0.80f && y > h * 0.32f && throttlePointer == -1) {
                throttlePointer = id;
                updateThrottle(y);
            }
            return true;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            for (int p = 0; p < event.getPointerCount(); p++) {
                int id = event.getPointerId(p);
                if (id == joystickPointer) updateJoystick(event.getX(p), event.getY(p));
                if (id == throttlePointer) updateThrottle(event.getY(p));
            }
            return true;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                || action == MotionEvent.ACTION_CANCEL) {
            int id = action == MotionEvent.ACTION_CANCEL ? -1 : event.getPointerId(index);
            if (id == joystickPointer || action == MotionEvent.ACTION_CANCEL) {
                joystickPointer = -1;
                rollInput = 0f;
                pitchInput = 0f;
                joystickX = 0f;
                joystickY = 0f;
                notifyControls();
            }
            if (id == throttlePointer || action == MotionEvent.ACTION_CANCEL) {
                throttlePointer = -1;
            }
            return true;
        }
        return true;
    }

    private void updateJoystick(float x, float y) {
        float centerX = getWidth() * 0.17f;
        float centerY = getHeight() * 0.77f;
        float dx = x - centerX;
        float dy = y - centerY;
        float radius = Math.max(1f, joystickRadius);
        joystickX = clamp(dx / radius, -1f, 1f);
        joystickY = clamp(dy / radius, -1f, 1f);
        rollInput = joystickX;
        pitchInput = -joystickY;
        notifyControls();
        invalidate();
    }

    private void updateThrottle(float y) {
        float top = getHeight() * 0.42f;
        float bottom = getHeight() * 0.88f;
        throttle = clamp(1f - (y - top) / Math.max(1f, bottom - top), 0f, 1f);
        notifyControls();
        invalidate();
    }

    private void notifyControls() {
        if (listener != null) listener.onControlsChanged(rollInput, pitchInput, throttle);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
