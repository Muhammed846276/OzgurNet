package com.buddyapps.dpitunnel;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Apple tarzı cam/su damlası küresi; durum değişince dalga ve parlama yayar. */
public class WaterDropView extends View {
    // Kapalı (yeşil) ve açık (kırmızı) paletler
    private static final int OFF_CORE = Color.parseColor("#DFFFF2");
    private static final int OFF_MID = Color.parseColor("#35B98D");
    private static final int OFF_DEEP = Color.parseColor("#145243");
    private static final int OFF_HALO = Color.parseColor("#5EE0B2");
    private static final int OFF_RIM = Color.parseColor("#B8FFE4");

    private static final int ON_CORE = Color.parseColor("#FFD5CE");
    private static final int ON_MID = Color.parseColor("#E05252");
    private static final int ON_DEEP = Color.parseColor("#6E1717");
    private static final int ON_HALO = Color.parseColor("#FF6A6A");
    private static final int ON_RIM = Color.parseColor("#FFD0C7");

    private float state = 0f;   // 0 = kapalı, 1 = açık
    private float ripple = 1f;  // 0..1, 1 = durağan
    private ValueAnimator stateAnim;
    private ValueAnimator rippleAnim;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path dropPath = new Path();

    public WaterDropView(Context c) {
        super(c);
    }

    public void setActive(boolean active) {
        float target = active ? 1f : 0f;
        if (stateAnim != null) stateAnim.cancel();
        stateAnim = ValueAnimator.ofFloat(state, target);
        stateAnim.setDuration(450);
        stateAnim.setInterpolator(new DecelerateInterpolator());
        stateAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                state = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        stateAnim.start();
        triggerRipple();
    }

    public void triggerRipple() {
        if (rippleAnim != null) rippleAnim.cancel();
        ripple = 0f;
        rippleAnim = ValueAnimator.ofFloat(0f, 1f);
        rippleAnim.setDuration(780);
        rippleAnim.setInterpolator(new DecelerateInterpolator());
        rippleAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                ripple = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        rippleAnim.start();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) / 2f - dp(5);
        if (r <= 0) return;

        int core = lerp(OFF_CORE, ON_CORE, state);
        int mid = lerp(OFF_MID, ON_MID, state);
        int deep = lerp(OFF_DEEP, ON_DEEP, state);
        int halo = lerp(OFF_HALO, ON_HALO, state);
        int rim = lerp(OFF_RIM, ON_RIM, state);

        float pulse = ripple < 1f ? (float) Math.sin(ripple * Math.PI) : 0f;
        float sx = 1f + 0.035f * pulse * (1f - ripple);
        float sy = 1f - 0.035f * pulse * (1f - ripple);

        c.save();
        c.translate(cx, cy);
        c.scale(sx, sy);
        c.translate(-cx, -cy);

        // Dış yumuşak ışıma (su damlasının ortamına yaydığı hale)
        paint.setShader(new RadialGradient(cx, cy, r * 0.55f, cx, cy, r * 1.42f,
                new long[]{p(withAlpha(halo, 70)), p(Color.TRANSPARENT)}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, r * 1.42f, paint);

        // Cam gövde: sol üstten gelen ışığa göre derinleşen küre
        paint.setShader(new RadialGradient(cx - r * 0.32f, cy - r * 0.38f, r * 0.06f,
                cx + r * 0.06f, cy + r * 0.1f, r * 1.08f,
                new long[]{p(core), p(mid), p(deep)}, new float[]{0f, 0.38f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);

        dropPath.reset();
        dropPath.addCircle(cx, cy, r, Path.Direction.CW);
        c.save();
        c.clipPath(dropPath);

        // Alttaki kırılma (refraction) parlaması
        paint.setShader(new RadialGradient(cx + r * 0.28f, cy + r * 0.44f, r * 0.04f,
                cx + r * 0.28f, cy + r * 0.44f, r * 0.9f,
                new long[]{p(withAlpha(rim, 85)), p(Color.TRANSPARENT)}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx + r * 0.28f, cy + r * 0.44f, r * 0.9f, paint);

        // Sol üstteki parlak su damlası yansıması
        RectF shine = new RectF(cx - r * 0.74f, cy - r * 0.88f, cx + r * 0.16f, cy - r * 0.18f);
        paint.setShader(new RadialGradient(shine.centerX(), shine.centerY(), r * 0.04f,
                shine.centerX(), shine.centerY(), r * 0.58f,
                new long[]{p(withAlpha(Color.WHITE, 155)), p(Color.TRANSPARENT)}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawOval(shine, paint);

        // Küçük keskin ışık noktası
        paint.setShader(null);
        paint.setColor(withAlpha(Color.WHITE, 190));
        c.drawCircle(cx - r * 0.42f, cy - r * 0.55f, dp(4), paint);

        // Durum değişince damla yüzeyinden geçen ışık şeridi
        if (ripple < 1f) {
            float sweep = -r * 1.2f + ripple * r * 2.4f;
            paint.setShader(new LinearGradient(cx + sweep - r * 0.28f, cy - r,
                    cx + sweep + r * 0.28f, cy + r,
                    new long[]{p(Color.TRANSPARENT), p(withAlpha(Color.WHITE, 95)), p(Color.TRANSPARENT)},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(cx - r, cy - r, cx + r, cy + r, paint);
        }
        c.restore();

        // İnce cam kenarı (üst sol daha parlak)
        paint.setShader(new SweepGradient(cx, cy,
                new long[]{p(withAlpha(rim, 230)), p(withAlpha(rim, 70)), p(withAlpha(Color.WHITE, 150)), p(withAlpha(rim, 70)), p(withAlpha(rim, 230))},
                new float[]{0f, 0.25f, 0.5f, 0.75f, 1f}));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2.5f));
        c.drawCircle(cx, cy, r - dp(1), paint);
        paint.setShader(null);

        // Dokunma/durum değişimi dalgası
        if (ripple < 1f) {
            float fade = 1f - ripple;
            paint.setColor(withAlpha(rim, (int) (185 * fade)));
            paint.setStrokeWidth(dp(3));
            c.drawCircle(cx, cy, r * (0.72f + 0.58f * ripple), paint);
            paint.setColor(withAlpha(core, (int) (70 * fade)));
            paint.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy, r, paint);
        }
        c.restore();
    }

    private static int lerp(int a, int b, float t) {
        return Color.argb(
                lerpCh(Color.alpha(a), Color.alpha(b), t),
                lerpCh(Color.red(a), Color.red(b), t),
                lerpCh(Color.green(a), Color.green(b), t),
                lerpCh(Color.blue(a), Color.blue(b), t));
    }

    private static int lerpCh(int a, int b, float t) {
        return (int) (a + (b - a) * t + 0.5f);
    }

    private static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    /** SDK 36 long[] renkleri packed Color gerektirir. */
    private static long p(int argb) {
        return Color.pack(argb);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
