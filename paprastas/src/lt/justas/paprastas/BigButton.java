package lt.justas.paprastas;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * Big tile with forgiving touch handling:
 *  - a touch that starts on the tile counts as a tap when lifted, however much the finger slid;
 *  - a touch held longer than Prefs.maxTapMs is ignored (resting palm / grip);
 *  - after a tap, any tap within Prefs.debounceMs is ignored (bounce, double tap).
 * Two layouts: tile (icon above label) and row (photo/icon left, label + sub-label right).
 */
class BigButton extends View {
    interface Action {
        void run();
    }

    /** Shared by all tiles in all screens, so a bounce can't hit the next screen's button. */
    static long lastFire;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint iconPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint badgeText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint photoPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Matrix shaderMatrix = new Matrix();

    private String icon;
    private String label;
    private String sub;
    private String badge;
    private boolean row;
    private int color = Ui.GREY;
    private int textColor = Color.WHITE;
    private Bitmap photo;
    private BitmapShader photoShader;
    private float iconDp = 60;
    private float labelDp = 30;
    private Action action;

    private boolean down;
    private long downAt;

    private final Runnable heldTooLong = new Runnable() {
        @Override
        public void run() {
            down = false;
            invalidate();
        }
    };

    BigButton(Context c) {
        super(c);
        labelPaint.setTypeface(Typeface.DEFAULT_BOLD);
        subPaint.setTypeface(Typeface.DEFAULT);
        iconPaint.setTextAlign(Paint.Align.CENTER);
        badgeText.setTypeface(Typeface.DEFAULT_BOLD);
        badgeText.setTextAlign(Paint.Align.CENTER);
        badgeText.setColor(Color.WHITE);
        border.setStyle(Paint.Style.STROKE);
        border.setColor(Color.WHITE);
        setHapticFeedbackEnabled(true);
    }

    BigButton set(String icon, String label, int color, int textColor) {
        this.icon = icon;
        this.label = label;
        this.color = color;
        this.textColor = textColor;
        setContentDescription(label);
        invalidate();
        return this;
    }

    BigButton sizes(float iconDp, float labelDp) {
        this.iconDp = iconDp;
        this.labelDp = labelDp;
        invalidate();
        return this;
    }

    BigButton row(boolean row) {
        this.row = row;
        invalidate();
        return this;
    }

    BigButton sub(String sub) {
        this.sub = sub;
        invalidate();
        return this;
    }

    BigButton badge(String badge) {
        this.badge = badge;
        invalidate();
        return this;
    }

    BigButton photo(Bitmap b) {
        photo = b;
        if (b != null) {
            photoShader = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            photoPaint.setShader(photoShader);
        } else {
            photoShader = null;
            photoPaint.setShader(null);
        }
        invalidate();
        return this;
    }

    BigButton onTap(Action a) {
        action = a;
        return this;
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (!enabled) down = false;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!isEnabled()) return true;
                down = true;
                downAt = e.getEventTime();
                removeCallbacks(heldTooLong);
                postDelayed(heldTooLong, Prefs.maxTapMs);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP: {
                removeCallbacks(heldTooLong);
                boolean wasDown = down;
                down = false;
                invalidate();
                long now = SystemClock.uptimeMillis();
                long held = e.getEventTime() - downAt;
                if (wasDown && isEnabled() && held <= Prefs.maxTapMs && now - lastFire >= Prefs.debounceMs) {
                    lastFire = now;
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    if (action != null) action.run();
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(heldTooLong);
                down = false;
                invalidate();
                return true;
            default:
                return true; // moves are ignored on purpose: sliding never cancels a tap
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float radius = 22 * d;

        rect.set(0, 0, w, h);
        fill.setColor(!isEnabled() ? 0xFF262626 : (down ? darker(color) : color));
        c.drawRoundRect(rect, radius, radius, fill);
        if (down) {
            float bw = 5 * d;
            border.setStrokeWidth(bw);
            rect.inset(bw / 2f, bw / 2f);
            c.drawRoundRect(rect, radius, radius, border);
        }

        int tc = isEnabled() ? textColor : 0xFF666666;
        if (row) drawRow(c, d, w, h, tc);
        else drawTile(c, d, w, h, tc);
        drawBadge(c, d, w);
    }

    private void drawTile(Canvas c, float d, float w, float h, int tc) {
        float pad = 12 * d;
        float scale = Prefs.textScale / 100f;
        boolean hasLabel = label != null && !label.isEmpty();
        boolean hasTop = photo != null || (icon != null && !icon.isEmpty());

        float labelSize = 0;
        labelPaint.setTextAlign(Paint.Align.CENTER);
        if (hasLabel) {
            labelSize = fit(labelPaint, label, w - 2 * pad, labelDp * d * scale, 12 * d);
            labelSize = Math.min(labelSize, h * (hasTop ? 0.30f : 0.55f));
            if (sharedLabelPx > 0) labelSize = Math.min(labelSize, sharedLabelPx);
            labelPaint.setTextSize(labelSize);
        }

        if (hasTop) {
            float top = pad;
            float bottom = hasLabel ? h - pad - labelSize * 1.3f : h - pad;
            float areaH = bottom - top;
            float cx = w / 2f, cy = top + areaH / 2f;
            if (photo != null) {
                drawPhoto(c, cx, cy, Math.min(areaH, w - 2 * pad) / 2f);
            } else {
                drawIcon(c, cx, cy, Math.min(iconDp * d * scale, areaH * 0.85f), tc);
            }
        }

        if (hasLabel) {
            labelPaint.setColor(tc);
            Paint.FontMetrics fm = labelPaint.getFontMetrics();
            float baseline = hasTop ? h - pad - fm.descent : h / 2f - (fm.ascent + fm.descent) / 2f;
            String t = TextUtils.ellipsize(label, labelPaint, w - 2 * pad, TextUtils.TruncateAt.END).toString();
            c.drawText(t, w / 2f, baseline, labelPaint);
        }
    }

    private void drawRow(Canvas c, float d, float w, float h, int tc) {
        float pad = 12 * d;
        float scale = Prefs.textScale / 100f;
        float x = 2 * pad;
        float side = h - 2 * pad;
        if (photo != null || (icon != null && !icon.isEmpty())) {
            float cx = pad + side / 2f, cy = h / 2f;
            if (photo != null) drawPhoto(c, cx, cy, side / 2f);
            else drawIcon(c, cx, cy, Math.min(iconDp * d * scale, side * 0.75f), tc);
            x = pad + side + pad;
        }
        float avail = w - x - pad;
        if (avail <= 0 || label == null) return;
        boolean hasSub = sub != null && !sub.isEmpty();

        labelPaint.setTextAlign(Paint.Align.LEFT);
        float ls = fit(labelPaint, label, avail, labelDp * d * scale, 12 * d);
        ls = Math.min(ls, h * (hasSub ? 0.36f : 0.5f));
        labelPaint.setTextSize(ls);
        labelPaint.setColor(tc);

        if (!hasSub) {
            Paint.FontMetrics fm = labelPaint.getFontMetrics();
            String t = TextUtils.ellipsize(label, labelPaint, avail, TextUtils.TruncateAt.END).toString();
            c.drawText(t, x, h / 2f - (fm.ascent + fm.descent) / 2f, labelPaint);
            return;
        }
        float ss = fit(subPaint, sub, avail, ls * 0.7f, 11 * d);
        subPaint.setTextSize(ss);
        subPaint.setTextAlign(Paint.Align.LEFT);
        subPaint.setColor(tc);
        subPaint.setAlpha(isEnabled() ? 215 : 120);
        Paint.FontMetrics fl = labelPaint.getFontMetrics();
        Paint.FontMetrics fs = subPaint.getFontMetrics();
        float lh = fl.descent - fl.ascent, sh = fs.descent - fs.ascent;
        float top = (h - lh - sh) / 2f;
        String t = TextUtils.ellipsize(label, labelPaint, avail, TextUtils.TruncateAt.END).toString();
        c.drawText(t, x, top - fl.ascent, labelPaint);
        String s = TextUtils.ellipsize(sub, subPaint, avail, TextUtils.TruncateAt.END).toString();
        c.drawText(s, x, top + lh - fs.ascent, subPaint);
    }

    private void drawPhoto(Canvas c, float cx, float cy, float r) {
        float bs = 2 * r / Math.min(photo.getWidth(), photo.getHeight());
        shaderMatrix.setScale(bs, bs);
        shaderMatrix.postTranslate(cx - photo.getWidth() * bs / 2f, cy - photo.getHeight() * bs / 2f);
        photoShader.setLocalMatrix(shaderMatrix);
        photoPaint.setAlpha(isEnabled() ? 255 : 90);
        c.drawCircle(cx, cy, r, photoPaint);
    }

    private void drawIcon(Canvas c, float cx, float cy, float size, int tc) {
        iconPaint.setTextSize(size);
        iconPaint.setColor(tc);
        iconPaint.setAlpha(isEnabled() ? 255 : 90);
        Paint.FontMetrics fm = iconPaint.getFontMetrics();
        c.drawText(icon, cx, cy - (fm.ascent + fm.descent) / 2f, iconPaint);
    }

    private void drawBadge(Canvas c, float d, float w) {
        if (badge == null || badge.isEmpty() || !isEnabled()) return;
        float scale = Prefs.textScale / 100f;
        float padX = 10 * d, padY = 5 * d;
        float maxW = w - 16 * d - 2 * padX;
        float ts = fit(badgeText, badge, maxW, 18 * d * scale, 10 * d);
        badgeText.setTextSize(ts);
        float tw = badgeText.measureText(badge);
        float bw = tw + 2 * padX, bh = ts + 2 * padY;
        float right = w - 8 * d, top = 8 * d;
        rect.set(right - bw, top, right, top + bh);
        badgeFill.setStyle(Paint.Style.FILL);
        badgeFill.setColor(0xFFD50000);
        c.drawRoundRect(rect, bh / 2f, bh / 2f, badgeFill);
        badgeFill.setStyle(Paint.Style.STROKE);
        badgeFill.setStrokeWidth(2 * d);
        badgeFill.setColor(Color.WHITE);
        c.drawRoundRect(rect, bh / 2f, bh / 2f, badgeFill);
        Paint.FontMetrics fm = badgeText.getFontMetrics();
        c.drawText(badge, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, badgeText);
    }

    private static float fit(Paint p, String t, float maxW, float start, float min) {
        p.setTextSize(start);
        float mw = p.measureText(t);
        if (mw <= maxW || mw <= 0) return start;
        float s = Math.max(min, start * maxW / mw * 0.97f);
        p.setTextSize(s);
        while (s > min && p.measureText(t) > maxW) {
            s -= 1;
            p.setTextSize(s);
        }
        return s;
    }

    /** Label size (px) this tile would use on its own; -1 before layout. */
    float naturalLabelPx() {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0 || label == null || label.isEmpty() || row) return -1;
        boolean hasTop = photo != null || (icon != null && !icon.isEmpty());
        float s = fit(labelPaint, label, w - 24 * d, labelDp * d * Prefs.textScale / 100f, 12 * d);
        return Math.min(s, h * (hasTop ? 0.30f : 0.55f));
    }

    /** Make a group of tiles share one label size (the smallest that fits all of them). */
    static void sameLabelSize(java.util.List<BigButton> group) {
        float min = Float.MAX_VALUE;
        for (BigButton b : group) {
            float s = b.naturalLabelPx();
            if (s > 0) min = Math.min(min, s);
        }
        if (min == Float.MAX_VALUE) return;
        for (BigButton b : group) {
            b.sharedLabelPx = min;
            b.invalidate();
        }
    }

    private float sharedLabelPx = -1;

    private static int darker(int c) {
        int r = (int) (Color.red(c) * 0.7f), g = (int) (Color.green(c) * 0.7f), b = (int) (Color.blue(c) * 0.7f);
        return Color.argb(255, r, g, b);
    }
}
