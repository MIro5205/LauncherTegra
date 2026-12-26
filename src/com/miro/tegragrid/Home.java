package com.miro.tegragrid;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.*;
import java.util.*;

public class Home extends Activity {
    static final int BG = 0xff000000, GREEN = 0xff39ff88,
            PINK = 0xffff2bd6, WHITE = 0xffe8fff2;
    static class App {
        String label; ComponentName cn; ResolveInfo ri; Bitmap icon;
    }

    private Grid view;
    private SharedPreferences prefs;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setFormat(PixelFormat.RGB_565);
        getWindow().setBackgroundDrawable(null);
        prefs = getSharedPreferences("p", 0);
        setContentView(view = new Grid(this));
    }

    @Override protected void onResume() {
        super.onResume();
        if (view.drawer) view.load();
        view.glitch();
    }

    @Override protected void onPause() {
        super.onPause();
        view.frame = 0;
        view.removeCallbacks(view.step);
    }

    @Override protected void onNewIntent(Intent i) { view.show(false); }

    @Override public void onBackPressed() { view.show(false); }

    class Grid extends View {
        boolean drawer, showHidden;
        int frame, scroll;
        private final Paint p = new Paint();
        private final Rect clip = new Rect(), src = new Rect(), dst = new Rect();
        private final Random random = new Random();
        private Bitmap wall;
        private final List<App> apps = new ArrayList<App>();
        private final GestureDetector gestures;
        private float downX, downY;

        final Runnable step = new Runnable() {
            public void run() {
                if (--frame > 0) postDelayed(this, 60);
                invalidate();
            }
        };

        Grid(Context c) {
            super(c);
            p.setTypeface(Typeface.MONOSPACE);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            o.inDither = true;
            try {
                java.io.InputStream in = c.getAssets().open("wall.png");
                wall = BitmapFactory.decodeStream(in, null, o);
                in.close();
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
            gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onSingleTapUp(MotionEvent e) { tap(e.getX(), e.getY()); return true; }
                @Override public void onLongPress(MotionEvent e) { toggleHidden(e.getX(), e.getY()); }
                @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                    if (drawer && Math.abs(dy) > Math.abs(dx)) {
                        int rows = (visible().size() + cols() - 1) / cols();
                        int max = Math.max(0, rows * cellH() + header() - getHeight());
                        scroll = Math.max(0, Math.min(max, scroll + (int) dy));
                        invalidate();
                    }
                    return true;
                }
            });
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            gestures.onTouchEvent(e);
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = e.getY();
            } else if (e.getAction() == MotionEvent.ACTION_UP) {
                float dx = e.getX() - downX;
                if (Math.abs(dx) > 120 && Math.abs(dx) > 2 * Math.abs(e.getY() - downY)) show(dx > 0);
            }
            return true;
        }

        void show(boolean d) {
            if (d == drawer) return;
            drawer = d;
            scroll = 0;
            showHidden = false;
            if (d) load();
            else apps.clear();   // home keeps no app list and no icons
            glitch();
        }

        void load() {
            PackageManager pm = getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            apps.clear();
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                if (ri.activityInfo.packageName.equals(getPackageName())) continue;
                App a = new App();
                a.ri = ri;
                a.cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
                a.label = ri.loadLabel(pm).toString();
                apps.add(a);
            }
            Collections.sort(apps, new Comparator<App>() {
                public int compare(App a, App b) { return a.label.compareToIgnoreCase(b.label); }
            });
            invalidate();
        }

        boolean hidden(App a) { return prefs.getBoolean(a.cn.flattenToString(), false); }

        List<App> visible() {
            List<App> out = new ArrayList<App>();
            for (App a : apps) if (showHidden || !hidden(a)) out.add(a);
            return out;
        }

        int cols() { return Math.max(1, getWidth() / 180); }
        int cellH() { return 188; }
        int header() { return 56; }

        App at(float x, float y) {
            if (!drawer || y < header()) return null;
            int i = ((int) y - header() + scroll) / cellH() * cols()
                    + Math.min(cols() - 1, (int) x / (getWidth() / cols()));
            List<App> v = visible();
            return i < v.size() ? v.get(i) : null;
        }

        void tap(float x, float y) {
            if (drawer && y < header()) {
                showHidden = !showHidden;
                scroll = 0;
                invalidate();
                return;
            }
            App a = at(x, y);
            if (a == null) return;
            try {
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(a.cn).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            } catch (RuntimeException e) {
                load();   // uninstalled or not exported
            }
        }

        void toggleHidden(float x, float y) {
            App a = at(x, y);
            if (a == null) return;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            prefs.edit().putBoolean(a.cn.flattenToString(), !hidden(a)).apply();
            invalidate();
        }

        /** The only animation: a few glitch frames, then fully idle. */
        void glitch() {
            removeCallbacks(step);
            frame = 7;
            invalidate();
            postDelayed(step, 60);
        }

        /** Redraws an icon as 36x24 green characters over a soft glow of itself. */
        Bitmap ascii(Drawable d) {
            final int W = 36, H = 24, S = 144;
            Bitmap small = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, W, H);
            d.draw(new Canvas(small));
            int[] px = new int[W * H], lum = new int[W * H];
            small.getPixels(px, 0, W, 0, 0, W, H);
            int lo = 255, hi = 0;
            for (int i = 0; i < px.length; i++) {
                lum[i] = (Color.red(px[i]) * 3 + Color.green(px[i]) * 6 + Color.blue(px[i])) / 10;
                if (Color.alpha(px[i]) < 64) continue;
                lo = Math.min(lo, lum[i]);
                hi = Math.max(hi, lum[i]);
            }
            Bitmap out = Bitmap.createBitmap(S, S, Bitmap.Config.RGB_565);
            Canvas c = new Canvas(out);
            c.drawColor(Color.BLACK);
            // shine: the icon itself, tinted green, faint and smoothly upscaled
            Paint glow = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            glow.setColorFilter(new PorterDuffColorFilter(0xff20ff50, PorterDuff.Mode.SRC_IN));
            glow.setAlpha(45);
            c.drawBitmap(small, null, new Rect(0, 0, S, S), glow);
            Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
            q.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            q.setTextSize(7);
            String ramp = ".:-=+17269608";
            for (int i = 0; i < px.length; i++) {
                if (Color.alpha(px[i]) < 64) continue;
                float v = hi - lo < 16 ? 0.8f : (lum[i] - lo) / (float) (hi - lo);
                v = 0.15f + 0.85f * v;
                int k = (int) (v * (ramp.length() - 1));
                int white = v > 0.8f ? (int) ((v - 0.8f) * 800) : 0;
                q.setColor(Color.rgb(white, 60 + (int) (195 * v), 20 + white));
                c.drawText(ramp, k, k + 1, i % W * 4, i / W * 6 + 6, q);
            }
            small.recycle();
            return out;
        }

        private void text(Canvas c, String s, float x, float y, float size, int color) {
            p.setTextSize(size);
            p.setColor(color);
            c.drawText(s, x, y, p);
        }

        @Override protected void onDraw(Canvas c) {
            c.drawColor(BG);
            if (drawer) drawDrawer(c);
            else drawHome(c);
        }

        /** The wallpaper, unscaled and centred; glitch frames shift a few slices of it. */
        private void drawHome(Canvas c) {
            int x = (getWidth() - wall.getWidth()) / 2, y = (getHeight() - wall.getHeight()) / 2;
            c.drawBitmap(wall, x, y, null);
            for (int i = 0; frame > 0 && i < 6; i++) {
                int top = random.nextInt(wall.getHeight() - 30), h = 4 + random.nextInt(26);
                int shift = random.nextInt(61) - 30;
                src.set(0, top, wall.getWidth(), top + h);
                dst.set(x + shift, y + top, x + shift + wall.getWidth(), y + top + h);
                c.drawBitmap(wall, src, dst, null);
            }
        }

        private void drawDrawer(Canvas c) {
            int cols = cols(), cw = getWidth() / cols;
            c.getClipBounds(clip);
            List<App> v = visible();
            for (int i = 0; i < v.size(); i++) {
                int x = i % cols * cw, y = header() + i / cols * cellH() - scroll;
                if (y > clip.bottom || y + cellH() < clip.top) continue;
                App a = v.get(i);
                if (a.icon == null) a.icon = ascii(a.ri.loadIcon(getPackageManager()));
                p.setAlpha(255);
                boolean hid = hidden(a);
                c.drawBitmap(a.icon, x + (cw - 144) / 2, y + 8, null);
                p.setTextSize(17);
                int n = p.breakText(a.label, true, cw - 12, null);
                String s = (hid ? "x " : "") + a.label.substring(0, n);
                text(c, s, x + (cw - p.measureText(s)) / 2, y + 174, 17, hid ? PINK : WHITE);
            }
            p.setColor(BG);
            c.drawRect(0, 0, getWidth(), header(), p);
            text(c, showHidden ? "[ done ]  hold an app to hide / unhide"
                    : "[ show hidden ]  hold an app to hide it", 24, 36, 20,
                    frame > 0 && frame % 2 == 0 ? PINK : GREEN);
        }
    }
}
