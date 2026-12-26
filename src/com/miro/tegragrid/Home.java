package com.miro.tegragrid;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class Home extends Activity {
    static final int BG = 0xff050807, DIM = 0xff12301f, GREEN = 0xff39ff88,
            CYAN = 0xff00e5ff, PINK = 0xffff2bd6, WHITE = 0xffe8fff2;
    /** 3x5 digit bitmaps, top row in the highest bits. */
    static final int[] FONT = {31599, 11415, 29671, 29647, 23497, 31183, 31215, 29257, 31727, 31695};

    static class App {
        String label; ComponentName cn; ResolveInfo ri; Bitmap icon;
    }

    private Grid view;
    private SharedPreferences prefs;
    private int battery = -1;
    private boolean charging;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
                int level = i.getIntExtra("level", 0) * 100 / Math.max(1, i.getIntExtra("scale", 100));
                boolean plug = i.getIntExtra("plugged", 0) != 0;
                if (level == battery && plug == charging) return;
                battery = level;
                charging = plug;
                view.invalidate();
            } else {
                view.glitch();
            }
        }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setFormat(PixelFormat.RGB_565);
        getWindow().setBackgroundDrawable(null);
        prefs = getSharedPreferences("p", 0);
        setContentView(view = new Grid(this));
    }

    @Override protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        registerReceiver(receiver, f);
        if (view.drawer) view.load();
        view.glitch();
    }

    @Override protected void onPause() {
        super.onPause();
        unregisterReceiver(receiver);
        view.frame = 0;
        view.removeCallbacks(view.step);
    }

    @Override protected void onNewIntent(Intent i) { view.show(false); }

    @Override public void onBackPressed() { view.show(false); }

    class Grid extends View {
        boolean drawer, showHidden;
        int frame, scroll;
        private final Paint p = new Paint();
        private final Rect band = new Rect(), clip = new Rect();
        private final Random random = new Random();
        private final List<App> apps = new ArrayList<App>();
        private final GestureDetector gestures;
        private float downX, downY;

        final Runnable step = new Runnable() {
            public void run() {
                if (--frame > 0) postDelayed(this, 60);
                invalidate(band);
            }
        };

        Grid(Context c) {
            super(c);
            p.setTypeface(Typeface.MONOSPACE);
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

        int cols() { return Math.max(1, getWidth() / 160); }
        int cellH() { return 150; }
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

        /** Samples an icon into 12x12 characters, keeping its hue pushed to neon. */
        Bitmap ascii(Drawable d) {
            Bitmap small = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, 12, 12);
            d.draw(new Canvas(small));
            Bitmap out = Bitmap.createBitmap(96, 96, Bitmap.Config.RGB_565);
            Canvas c = new Canvas(out);
            c.drawColor(BG);
            Paint q = new Paint();
            q.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            q.setTextSize(11);
            float[] hsv = new float[3];
            String ramp = ".:-=+*#%@";
            for (int y = 0; y < 12; y++) {
                for (int x = 0; x < 12; x++) {
                    int px = small.getPixel(x, y);
                    if (Color.alpha(px) < 64) continue;
                    Color.colorToHSV(px, hsv);
                    int i = (int) (hsv[2] * (ramp.length() - 1));
                    hsv[1] = hsv[1] < 0.2f ? 0 : 1;
                    hsv[2] = 1;
                    q.setColor(Color.HSVToColor(hsv));
                    c.drawText(ramp, i, i + 1, x * 8 + 1, y * 8 + 8, q);
                }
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

        private void drawHome(Canvas c) {
            int w = getWidth(), h = getHeight();
            c.getClipBounds(clip);
            // static hex noise, seeded per row so partial redraws match
            p.setTextSize(16);
            int chars = (int) (w / p.measureText("0")) + 1;
            for (int y = 24, row = 0; y < h; y += 24, row++) {
                if (y < clip.top || y - 16 > clip.bottom) continue;
                Random r = new Random(row * 7919L);
                char[] line = new char[chars];
                for (int i = 0; i < chars; i++)
                    line[i] = r.nextInt(5) == 0 ? "0123456789ABCDEF/<>_".charAt(r.nextInt(20)) : ' ';
                p.setColor(DIM);
                c.drawText(line, 0, chars, 0, y, p);
            }

            Calendar now = Calendar.getInstance();
            int hour = now.get(Calendar.HOUR_OF_DAY), min = now.get(Calendar.MINUTE);
            if (!android.text.format.DateFormat.is24HourFormat(getContext()))
                hour = (hour + 11) % 12 + 1;
            int[] digits = {hour / 10, hour % 10, -1, min / 10, min % 10};
            int b = Math.min(w / 24, h / 10);
            int left = (w - 19 * b) / 2, top = h / 2 - 3 * b;
            band.set(0, top - b, w, top + 6 * b);

            p.setTextSize(b * 0.55f);
            float fit = b / p.measureText("##");
            p.setTextSize(b * 0.55f * fit);
            for (int row = 0; row < 5; row++) {
                int shift = frame > 0 ? random.nextInt(b) - b / 2 : 0;
                p.setColor(frame > 0 && random.nextInt(3) == 0
                        ? (random.nextBoolean() ? PINK : CYAN) : GREEN);
                for (int d = 0; d < 5; d++) {
                    for (int col = 0; col < 3; col++) {
                        boolean on = digits[d] < 0 ? col == 1 && (row == 1 || row == 3)
                                : (FONT[digits[d]] >> (14 - row * 3 - col) & 1) != 0;
                        if (!on) continue;
                        int x = left + (d * 4 + col) * b + shift, y = top + row * b;
                        c.drawText("#@", x, y + b / 2, p);
                        c.drawText("@#", x, y + b, p);
                    }
                }
            }

            String date = new SimpleDateFormat("EEE dd MMM", Locale.US).format(now.getTime());
            text(c, "> " + date.toUpperCase(Locale.US), left, top + 7 * b, 26, WHITE);
            if (battery >= 0) {
                int n = battery / 5;
                String bar = "####################".substring(0, n) + "....................".substring(n);
                text(c, "> PWR [" + bar + "] " + battery + "%" + (charging ? " +CHG" : ""),
                        left, top + 7 * b + 36, 26, battery <= 15 ? PINK : CYAN);
            }
            text(c, "swipe right >> apps", 24, h - 24, 18, GREEN);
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
                c.drawBitmap(a.icon, x + (cw - 96) / 2, y + 8, null);
                p.setTextSize(17);
                int n = p.breakText(a.label, true, cw - 12, null);
                String s = (hid ? "x " : "") + a.label.substring(0, n);
                text(c, s, x + (cw - p.measureText(s)) / 2, y + 128, 17, hid ? PINK : WHITE);
            }
            p.setColor(BG);
            c.drawRect(0, 0, getWidth(), header(), p);
            text(c, showHidden ? "[ done ]  hold an app to hide / unhide"
                    : "[ show hidden ]  hold an app to hide it", 24, 36, 20,
                    frame > 0 && frame % 2 == 0 ? PINK : GREEN);
            band.set(0, 0, getWidth(), header());
        }
    }
}
