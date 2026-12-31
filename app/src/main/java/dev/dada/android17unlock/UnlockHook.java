package dev.dada.android17unlock;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Application;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;

import java.lang.reflect.Method;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Prototype only. Samsung's private unlock callback varies by One UI build.
 * This hooks likely KeyguardViewMediator completion methods and draws a
 * non-interactive overlay. Confirm the matching method in LSPosed logs first.
 */
public final class UnlockHook implements IXposedHookLoadPackage {
    private static final String TAG = "A17UnlockPort";
    private static volatile long lastRun;
    private static volatile boolean installed;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName)) return;
        try {
            Class<?> mediator = XposedHelpers.findClass(
                    "com.android.systemui.keyguard.KeyguardViewMediator",
                    lpparam.classLoader);
            hookNamedMethods(mediator, "keyguardDone");
            hookNamedMethods(mediator, "handleKeyguardDone");
            hookNamedMethods(mediator, "keyguardDonePending");
            XposedBridge.log(TAG + ": candidate hooks installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": mediator class lookup failed: " + t);
        }
    }

    private void hookNamedMethods(Class<?> type, String name) {
        for (Method method : type.getDeclaredMethods()) {
            if (!method.getName().equals(name)) continue;
            try {
                XposedBridge.hookMethod(method, new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam param) {
                        long now = System.currentTimeMillis();
                        if (now - lastRun < 1800) return;
                        lastRun = now;
                        showAnimation();
                    }
                });
                XposedBridge.log(TAG + ": hooked " + type.getName() + "." + name);
                installed = true;
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": hook failed " + name + ": " + t);
            }
        }
    }

    private void showAnimation() {
        try {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                attachOverlay();
            } else {
                android.os.Handler h = new android.os.Handler(Looper.getMainLooper());
                h.post(this::attachOverlay);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": animation launch failed: " + t);
        }
    }

    private void attachOverlay() {
        try {
            Application app = (Application) XposedHelpers.callStaticMethod(
                    XposedHelpers.findClass("android.app.ActivityThread", null),
                    "currentApplication");
            if (app == null) return;
            Context context = app;
            WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) return;

            UnlockAnimationView view = new UnlockAnimationView(context);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_STATUS_BAR_SUB_PANEL,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    android.graphics.PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.setTitle(TAG);
            wm.addView(view, lp);
            view.start(() -> {
                try { wm.removeView(view); } catch (Throwable ignored) {}
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": overlay unavailable on this firmware: " + t);
        }
    }

    static final class UnlockAnimationView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();
        private float progress;
        private float alpha = 1f;
        private final float density;
        private Runnable onEnd;

        UnlockAnimationView(Context context) {
            super(context);
            density = getResources().getDisplayMetrics().density;
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
        }

        void start(Runnable end) {
            onEnd = end;
            ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(920);
            animator.setInterpolator(new PathInterpolator(0.18f, 0.72f, 0.22f, 1f));
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                alpha = progress < 0.72f ? 1f : 1f - ((progress - 0.72f) / 0.28f);
                invalidate();
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (onEnd != null) onEnd.run();
                }
            });
            animator.start();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float scale = density;
            float p = Math.min(1f, Math.max(0f, progress));
            float radius = (42f + 34f * p) * scale;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(5.5f * scale);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0xFFE9DFFF);
            paint.setAlpha((int)(238 * alpha));
            arc.set(cx - radius, cy - radius, cx + radius, cy + radius);
            // A rotating open crescent/ring, matching the reference's pale violet sweep.
            canvas.drawArc(arc, -105f + 245f * p, 250f + 75f * (1f - p), false, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFD8C5FF);
            paint.setAlpha((int)(185 * alpha * (1f - p)));
            float dotR = (3.5f + 2f * p) * scale;
            canvas.drawCircle(cx + radius * 0.72f, cy - radius * 0.72f, dotR, paint);

            // The arc expands and fades so it does not permanently cover the launcher.
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha((int)(35 * alpha * (1f - p)));
            canvas.drawCircle(cx, cy, radius * (0.45f + 0.7f * p), paint);
        }
    }
}
