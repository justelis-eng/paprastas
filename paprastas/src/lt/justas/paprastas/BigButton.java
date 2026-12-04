package lt.justas.paprastas;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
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
 * Layouts:
 *  - tile:   icon in a soft circle (or photo / initials) above a centred label;
 *  - row:    card with a round coloured icon/photo/initials on the left, label + sub-label;
 *  - inline: icon and label side by side, centred (Back, Next, Call buttons).
 */
class BigButton extends View {
    interface Action {
        void run();
    }

    /** Shared by all tiles in all screens, so a bounce can't hit the next screen's button. */
    static long lastFire;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint iconPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint badgeText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint photoPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Rect bounds = new Rect();
    private final Matrix shaderMatrix = new Matrix();

    private String icon, label, sub, badge, initials;
    private boolean row, inline, filled;
    private int color = Ui.GREY;
    private Bitmap appIcon;
    private final Rect iconDst = new Rect();
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private int textColor = Color.WHITE;
    private Bitmap photo;
    private BitmapShader photoShader;
    private float iconDp = 60;
    private float labelDp = 30;
    private float sharedLabelPx = -1;
    private Action action;

    private boolean down;
    private long downAt;

    private LinearGradient gradient;
    private int gradientFor, gradientH;

    private final Runnable heldTooLong = new Runnable() {
        @Override
        public void run() {
            release();
        }
    };

    BigButton(Context c) {
        super(c);
        labelPaint.setTypeface(Ui.medium());
        badgeText.setTypeface(Ui.medium());
        badgeText.setTextAlign(Paint.Align.CENTER);
        badgeText.setColor(Color.WHITE);
        iconPaint.setTextAlign(Paint.Align.CENTER);
        stroke.setStyle(Paint.Style.STROKE);
        setHapticFeedbackEnabled(true);
    }

    /** Another app's launcher icon, drawn as is (already shaped by the system). */
    BigButton appIcon(Bitmap b) {
        appIcon = b;
        invalidate();
        return this;
    }

    BigButton set(String icon, String label, int color, int textColor) {
        this.icon = icon;
        this.label = label;
        this.color = color;
        this.textColor = color == Ui.GREY ? Theme.text : textColor;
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

    /** Card row: icon/photo/initials circle on the left, label + sub-label. */
    BigButton row(boolean row) {
        this.row = row;
        invalidate();
        return this;
    }

    /** Icon and label side by side, centred. */
    BigButton inline(boolean inline) {
        this.inline = inline;
        invalidate();
        return this;
    }

    /** Row drawn in its own colour instead of as a neutral card (banners). */
    BigButton filled(boolean filled) {
        this.filled = filled;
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

    /** Letters shown in a coloured circle when there is no photo (e.g. "JP"). */
    BigButton initials(String initials) {
        this.initials = initials;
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
        if (!enabled) release();
        setAlpha(enabled ? 1f : 0.35f);
        invalidate();
    }

    // ------------------------------------------------------------------ touch

    private void press() {
        down = true;
        animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
        invalidate();
    }

    private void release() {
        down = false;
        animate().scaleX(1f).scaleY(1f).setDuration(140).start();
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!isEnabled()) return true;
                downAt = e.getEventTime();
                removeCallbacks(heldTooLong);
                postDelayed(heldTooLong, Prefs.maxTapMs);
                press();
                return true;
            case MotionEvent.ACTION_UP: {
                removeCallbacks(heldTooLong);
                boolean wasDown = down;
                release();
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
                release();
                return true;
            default:
                return true; // moves are ignored on purpose: sliding never cancels a tap
        }
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float radius = Math.min((row || inline ? 22 : 28) * d, h / 2f);
        rect.set(0, 0, w, h);

        boolean card = row && !filled;
        if (card) {
            fill.setShader(null);
            fill.setColor(Theme.surface);
            c.drawRoundRect(rect, radius, radius, fill);
            if (!Theme.dark) {
                stroke.setStrokeWidth(d);
                stroke.setColor(Theme.border);
                rect.inset(d / 2f, d / 2f);
                c.drawRoundRect(rect, radius, radius, stroke);
                rect.set(0, 0, w, h);
            }
        } else {
            if (gradient == null || gradientFor != color || gradientH != (int) h) {
                gradient = new LinearGradient(0, 0, 0, h, lighter(color, 0.14f), color, Shader.TileMode.CLAMP);
                gradientFor = color;
                gradientH = (int) h;
            }
            fill.setColor(Color.WHITE); // opaque: the paint's alpha also scales the gradient
            fill.setShader(gradient);
            c.drawRoundRect(rect, radius, radius, fill);
            fill.setShader(null);
        }
        if (down) {
            fill.setColor(0x26000000);
            c.drawRoundRect(rect, radius, radius, fill);
        }

        if (inline) drawInline(c, d, w, h);
        else if (row) drawRow(c, d, w, h, card);
        else drawTile(c, d, w, h);
        drawBadge(c, d, w);
    }

    private void drawTile(Canvas c, float d, float w, float h) {
        float pad = 12 * d;
        float scale = Prefs.textScale / 100f;
        boolean hasLabel = label != null && !label.isEmpty();
        boolean hasTop = photo != null || appIcon != null || initials != null || (icon != null && !icon.isEmpty());

        float labelSize = 0;
        labelPaint.setTextAlign(Paint.Align.CENTER);
        if (hasLabel) {
            labelSize = fit(labelPaint, label, w - 2 * pad, labelDp * d * scale, 12 * d);
            labelSize = Math.min(labelSize, h * (hasTop ? 0.24f : 0.5f));
            if (sharedLabelPx > 0) labelSize = Math.min(labelSize, sharedLabelPx);
            labelPaint.setTextSize(labelSize);
        }

        if (hasTop) {
            float top = pad;
            float bottom = hasLabel ? h - pad - labelSize * 1.45f : h - pad;
            float areaH = bottom - top;
            float cx = w / 2f, cy = top + areaH / 2f;
            float r = Math.min(areaH, w - 2 * pad) / 2f;
            if (photo != null) {
                drawPhoto(c, cx, cy, r * 0.96f, d);
            } else if (appIcon != null) {
                float half = Math.min(r * 0.86f, iconDp * d * Prefs.textScale / 100f * 0.95f);
                iconDst.set(Math.round(cx - half), Math.round(cy - half), Math.round(cx + half), Math.round(cy + half));
                c.drawBitmap(appIcon, null, iconDst, bitmapPaint);
            } else if (initials != null) {
                drawInitials(c, cx, cy, r * 0.9f, color == Ui.GREY ? Ui.avatarColor(label) : 0x33FFFFFF);
            } else if (Icons.isSymbol(icon)) {
                float cr = Math.min(r * 0.82f, iconDp * d * scale * 0.75f);
                circle.setColor((textColor & 0x00FFFFFF) | 0x2E000000);
                c.drawCircle(cx, cy, cr, circle);
                drawGlyph(c, icon, cx, cy, cr * 1.25f, textColor);
            } else {
                drawGlyph(c, icon, cx, cy, Math.min(iconDp * d * scale, areaH * 0.85f), textColor);
            }
        }

        if (hasLabel) {
            labelPaint.setColor(textColor);
            Paint.FontMetrics fm = labelPaint.getFontMetrics();
            float baseline = hasTop ? h - pad - labelSize * 0.25f - fm.descent : h / 2f - (fm.ascent + fm.descent) / 2f;
            String t = TextUtils.ellipsize(label, labelPaint, w - 2 * pad, TextUtils.TruncateAt.END).toString();
            c.drawText(t, w / 2f, baseline, labelPaint);
        }
    }

    private void drawRow(Canvas c, float d, float w, float h, boolean card) {
        float pad = 12 * d;
        float scale = Prefs.textScale / 100f;
        int fg = card ? Theme.text : textColor;
        int fg2 = card ? Theme.text2 : ((textColor & 0x00FFFFFF) | 0xD0000000);
        float x = 2 * pad;
        float side = h - 2 * pad;
        float cx = pad + side / 2f, cy = h / 2f, r = side / 2f;
        if (photo != null) {
            drawPhoto(c, cx, cy, r, d);
            x = pad + side + 14 * d;
        } else if (initials != null) {
            drawInitials(c, cx, cy, r, card ? color : 0x33FFFFFF);
            x = pad + side + 14 * d;
        } else if (Icons.isSymbol(icon)) {
            circle.setColor(card ? color : 0x33FFFFFF);
            c.drawCircle(cx, cy, r, circle);
            drawGlyph(c, icon, cx, cy, Math.min(r * 1.25f, iconDp * d * scale), Color.WHITE);
            x = pad + side + 14 * d;
        } else if (icon != null && !icon.isEmpty()) {
            drawGlyph(c, icon, cx, cy, Math.min(iconDp * d * scale, side * 0.75f), fg);
            x = pad + side + 14 * d;
        }
        float avail = w - x - pad;
        if (avail <= 0 || label == null) return;
        boolean hasSub = sub != null && !sub.isEmpty();

        labelPaint.setTextAlign(Paint.Align.LEFT);
        float ls = fit(labelPaint, label, avail, labelDp * d * scale, 12 * d);
        ls = Math.min(ls, h * (hasSub ? 0.34f : 0.42f));
        labelPaint.setTextSize(ls);
        labelPaint.setColor(fg);
        if (!hasSub) {
            Paint.FontMetrics fm = labelPaint.getFontMetrics();
            String t = TextUtils.ellipsize(label, labelPaint, avail, TextUtils.TruncateAt.END).toString();
            c.drawText(t, x, h / 2f - (fm.ascent + fm.descent) / 2f, labelPaint);
            return;
        }
        float ss = fit(subPaint, sub, avail, ls * 0.68f, 11 * d);
        subPaint.setTextSize(ss);
        subPaint.setTextAlign(Paint.Align.LEFT);
        subPaint.setColor(fg2);
        Paint.FontMetrics fl = labelPaint.getFontMetrics();
        Paint.FontMetrics fs = subPaint.getFontMetrics();
        float lh = fl.descent - fl.ascent, sh = fs.descent - fs.ascent;
        float top = (h - lh - sh) / 2f;
        String t = TextUtils.ellipsize(label, labelPaint, avail, TextUtils.TruncateAt.END).toString();
        c.drawText(t, x, top - fl.ascent, labelPaint);
        String s = TextUtils.ellipsize(sub, subPaint, avail, TextUtils.TruncateAt.END).toString();
        c.drawText(s, x, top + lh - fs.ascent, subPaint);
    }

    private void drawInline(Canvas c, float d, float w, float h) {
        float pad = 14 * d;
        float scale = Prefs.textScale / 100f;
        boolean hasLabel = label != null && !label.isEmpty();
        boolean hasIcon = icon != null && !icon.isEmpty();
        float gap = 12 * d;
        float ls = 0, lw = 0;
        float gs = hasIcon ? Math.min(h * 0.55f, iconDp * d * scale) : 0;
        if (hasLabel) {
            labelPaint.setTextAlign(Paint.Align.LEFT);
            float avail = w - 2 * pad - (hasIcon ? gs + gap : 0);
            ls = fit(labelPaint, label, avail, labelDp * d * scale, 12 * d);
            ls = Math.min(ls, h * 0.42f);
            labelPaint.setTextSize(ls);
            lw = Math.min(labelPaint.measureText(label), avail);
            if (hasIcon) gs = Math.min(gs, ls * 1.5f);
        }
        float glyphW = hasIcon ? gs * 0.8f : 0;
        float total = glyphW + (hasIcon && hasLabel ? gap : 0) + lw;
        float x = (w - total) / 2f;
        if (hasIcon) {
            drawGlyph(c, icon, x + glyphW / 2f, h / 2f, gs, textColor);
            x += glyphW + (hasLabel ? gap : 0);
        }
        if (hasLabel) {
            labelPaint.setColor(textColor);
            Paint.FontMetrics fm = labelPaint.getFontMetrics();
            String t = TextUtils.ellipsize(label, labelPaint, lw + 1, TextUtils.TruncateAt.END).toString();
            c.drawText(t, x, h / 2f - (fm.ascent + fm.descent) / 2f, labelPaint);
        }
    }

    private void drawGlyph(Canvas c, String g, float cx, float cy, float size, int col) {
        iconPaint.setTypeface(Icons.isSymbol(g) ? Icons.typeface(getContext()) : Typeface.DEFAULT);
        iconPaint.setTextSize(size);
        iconPaint.setColor(col);
        iconPaint.getTextBounds(g, 0, g.length(), bounds);
        c.drawText(g, cx, cy - bounds.exactCenterY(), iconPaint);
    }

    private void drawInitials(Canvas c, float cx, float cy, float r, int bg) {
        circle.setColor(bg);
        c.drawCircle(cx, cy, r, circle);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(r * (initials.length() > 1 ? 0.78f : 0.95f));
        labelPaint.setColor(Color.WHITE);
        labelPaint.getTextBounds(initials, 0, initials.length(), bounds);
        c.drawText(initials, cx, cy - bounds.exactCenterY(), labelPaint);
    }

    private void drawPhoto(Canvas c, float cx, float cy, float r, float d) {
        float bs = 2 * r / Math.min(photo.getWidth(), photo.getHeight());
        shaderMatrix.setScale(bs, bs);
        shaderMatrix.postTranslate(cx - photo.getWidth() * bs / 2f, cy - photo.getHeight() * bs / 2f);
        photoShader.setLocalMatrix(shaderMatrix);
        c.drawCircle(cx, cy, r, photoPaint);
        stroke.setStrokeWidth(2.5f * d);
        stroke.setColor(0x66FFFFFF);
        c.drawCircle(cx, cy, r, stroke);
    }

    private void drawBadge(Canvas c, float d, float w) {
        if (badge == null || badge.isEmpty() || !isEnabled()) return;
        float scale = Prefs.textScale / 100f;
        float padX = 11 * d, padY = 6 * d;
        float maxW = w - 16 * d - 2 * padX;
        float ts = fit(badgeText, badge, maxW, 17 * d * scale, 10 * d);
        badgeText.setTextSize(ts);
        float tw = badgeText.measureText(badge);
        float bw = tw + 2 * padX, bh = ts + 2 * padY;
        float right = w - 10 * d, top = 10 * d;
        rect.set(right - bw, top, right, top + bh);
        badgeFill.setColor(0xFFFF3B30);
        c.drawRoundRect(rect, bh / 2f, bh / 2f, badgeFill);
        Paint.FontMetrics fm = badgeText.getFontMetrics();
        c.drawText(badge, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, badgeText);
    }

    // ------------------------------------------------------------------ helpers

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
        if (w <= 0 || h <= 0 || label == null || label.isEmpty() || row || inline) return -1;
        boolean hasTop = photo != null || initials != null || (icon != null && !icon.isEmpty());
        float s = fit(labelPaint, label, w - 24 * d, labelDp * d * Prefs.textScale / 100f, 12 * d);
        return Math.min(s, h * (hasTop ? 0.24f : 0.5f));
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

    private static int lighter(int c, float f) {
        int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
        r += (int) ((255 - r) * f);
        g += (int) ((255 - g) * f);
        b += (int) ((255 - b) * f);
        return Color.argb(Color.alpha(c), r, g, b);
    }
}
