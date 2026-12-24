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
                if (!isEnabled() || action == null) return true; // nothing to do: no press effect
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
                drawGlyph(c, icon, cx, cy, cr * (thinGlyph(icon) ? 1.7f : 1.25f), textColor);
            } else {
                drawGlyph(c, icon, cx, cy, Math.min(iconDp * d * scale, areaH * 0.85f), textColor);
            }
        }

        if (hasLabel) {
            labelPaint.setColor(textColor);
            Paint.FontMetrics fm = labelPaint.getFontMetrics();
            float baseline = hasTop ? h - pad - labelSize * 0.25f - fm.descent : h / 2f - (fm.ascent + fm.descent) / 2f;
            drawFitted(c, labelPaint, label, w / 2f, baseline, w - 2 * pad);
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

        // Name on one or two lines, the small line under it on one or two lines:
        // whichever keeps the name biggest while the small line stays readable.
        float target = labelDp * d * scale;
        float maxH = h - 16 * d;
        String[][] labelOpts = {new String[]{label}, splitLine(label, " ")};
        String[][] subOpts = hasSub ? new String[][]{new String[]{sub}, splitLine(sub, " · ")} : new String[][]{new String[0]};
        String[] bestL = labelOpts[0], bestS = subOpts[0];
        float bestLs = -1, bestSs = 0;
        boolean bestOk = false;
        int bestLines = 99;
        for (String[] L : labelOpts) {
            if (L == null) continue;
            for (String[] S : subOpts) {
                if (S == null) continue;
                float ls = target;
                for (String t : L) ls = Math.min(ls, fit(labelPaint, t, avail, target, 12 * d));
                if (L.length == 1 && S.length == 0) ls = Math.min(ls, h * 0.42f);
                float ss = 0;
                if (S.length > 0) {
                    ss = ls * 0.68f;
                    for (String t : S) ss = Math.min(ss, fit(subPaint, t, avail, ls * 0.68f, 11 * d));
                }
                float need = (L.length * ls + S.length * ss) * 1.17f;
                if (need > maxH) {
                    float k = maxH / need;
                    ls *= k;
                    ss *= k;
                }
                boolean ok = S.length == 0 || ss >= 12.5f * d;
                int lines = L.length + S.length;
                boolean better;
                if (ok != bestOk) better = ok;
                else if (lines < bestLines) better = ls > bestLs * 1.12f;   // fewer lines unless clearly smaller
                else if (lines > bestLines) better = ls > bestLs * 1.12f;   // more lines only if clearly bigger
                else better = ls > bestLs;
                if (bestLs < 0 || better) {
                    bestL = L;
                    bestS = S;
                    bestLs = ls;
                    bestSs = ss;
                    bestOk = ok;
                    bestLines = lines;
                }
            }
        }

        labelPaint.setTextAlign(Paint.Align.LEFT);
        labelPaint.setTextSize(bestLs);
        labelPaint.setColor(fg);
        subPaint.setTextAlign(Paint.Align.LEFT);
        subPaint.setTextSize(bestSs);
        subPaint.setColor(fg2);
        Paint.FontMetrics fl = labelPaint.getFontMetrics();
        Paint.FontMetrics fs = subPaint.getFontMetrics();
        float lh = fl.descent - fl.ascent, sh = fs.descent - fs.ascent;
        float y = (h - bestL.length * lh - bestS.length * sh) / 2f;
        for (String t : bestL) {
            drawFitted(c, labelPaint, t, x, y - fl.ascent, avail);
            y += lh;
        }
        for (String t : bestS) {
            drawFitted(c, subPaint, t, x, y - fs.ascent, avail);
            y += sh;
        }
    }

    /** Two lines split at the separator nearest the middle, or null if there is none. */
    private static String[] splitLine(String t, String sep) {
        int best = -1;
        for (int i = t.indexOf(sep); i > 0; i = t.indexOf(sep, i + 1)) {
            if (best < 0 || Math.abs(i - t.length() / 2) < Math.abs(best - t.length() / 2)) best = i;
        }
        if (best <= 0 || best + sep.length() >= t.length()) return null;
        return new String[]{t.substring(0, best).trim(), t.substring(best + sep.length()).trim()};
    }

    /**
     * Inline label size for this button: icon beside the text, or (when that would make the
     * text much smaller, e.g. a narrow button) icon above the text. stacked[0] tells which.
     */
    private float inlineLabelPx(float d, float w, float h, boolean useShared, boolean[] stacked) {
        float pad = 14 * d, gap = 12 * d;
        float scale = Prefs.textScale / 100f;
        boolean hasIcon = icon != null && !icon.isEmpty();
        float cap = useShared && sharedLabelPx > 0 ? sharedLabelPx : Float.MAX_VALUE;
        float target = Math.min(Math.min(labelDp * d * scale, h * 0.42f), cap);
        float gs0 = hasIcon ? Math.min(h * 0.55f, iconDp * d * scale) : 0;
        float ls = fit(labelPaint, label, w - 2 * pad - (hasIcon ? gs0 * 0.8f + gap : 0), target, 12 * d);
        if (hasIcon) {
            // the icon shrinks with small text, which leaves the text a little more room
            float gs = Math.min(gs0, ls * 1.5f);
            ls = fit(labelPaint, label, w - 2 * pad - gs * 0.8f - gap, target, 12 * d);
        }
        stacked[0] = false;
        if (hasIcon) {
            float st = Math.min(Math.min(labelDp * d * scale, h * 0.3f), cap);
            float ss = fit(labelPaint, label, w - 2 * pad, st, 12 * d);
            if (ss > ls * 1.15f) {
                stacked[0] = true;
                return ss;
            }
        }
        return ls;
    }

    private final boolean[] stackedOut = new boolean[1];

    private void drawInline(Canvas c, float d, float w, float h) {
        float pad = 14 * d, gap = 12 * d;
        float scale = Prefs.textScale / 100f;
        boolean hasLabel = label != null && !label.isEmpty();
        boolean hasIcon = icon != null && !icon.isEmpty();
        float gs = hasIcon ? Math.min(h * 0.55f, iconDp * d * scale) : 0;
        if (!hasLabel) {
            if (hasIcon) drawGlyph(c, icon, w / 2f, h / 2f, gs, textColor);
            return;
        }
        float ls = inlineLabelPx(d, w, h, true, stackedOut);
        labelPaint.setTextSize(ls);
        labelPaint.setColor(textColor);
        Paint.FontMetrics fm = labelPaint.getFontMetrics();
        if (stackedOut[0]) {
            // icon above the text
            labelPaint.setTextAlign(Paint.Align.CENTER);
            float th = fm.descent - fm.ascent;
            float g = Math.min(gs, Math.max(ls, h - 2 * pad - th - 4 * d));
            float top = (h - (g + 4 * d + th)) / 2f;
            drawGlyph(c, icon, w / 2f, top + g / 2f, g, textColor);
            drawFitted(c, labelPaint, label, w / 2f, top + g + 4 * d - fm.ascent, w - 2 * pad);
            return;
        }
        if (hasIcon) gs = Math.min(gs, ls * 1.5f);
        labelPaint.setTextAlign(Paint.Align.LEFT);
        float glyphW = hasIcon ? gs * 0.8f : 0;
        float avail = w - 2 * pad - (hasIcon ? glyphW + gap : 0);
        float lw = Math.min(labelPaint.measureText(label), avail);
        float x = (w - (glyphW + (hasIcon ? gap : 0) + lw)) / 2f;
        if (hasIcon) {
            drawGlyph(c, icon, x + glyphW / 2f, h / 2f, gs, textColor);
            x += glyphW + gap;
        }
        drawFitted(c, labelPaint, label, x, h / 2f - (fm.ascent + fm.descent) / 2f, avail);
    }

    /**
     * Draws a label that was sized to fit. If it is still a little too wide (fonts measure
     * slightly differently), it is narrowed a bit; "…" only when even that is not enough.
     */
    private static void drawFitted(Canvas c, TextPaint p, String t, float x, float y, float maxW) {
        float tw = p.measureText(t);
        if (tw <= maxW) {
            c.drawText(t, x, y, p);
            return;
        }
        float sx = maxW / tw;
        p.setTextScaleX(Math.max(0.82f, sx));
        if (sx < 0.82f) t = TextUtils.ellipsize(t, p, maxW, TextUtils.TruncateAt.END).toString();
        c.drawText(t, x, y, p);
        p.setTextScaleX(1f);
    }

    /** Arrows and chevrons look small at the normal icon size. */
    private static boolean thinGlyph(String g) {
        return Icons.CHEVRON_LEFT.equals(g) || Icons.CHEVRON_RIGHT.equals(g)
                || Icons.KEYBOARD_ARROW_UP.equals(g) || Icons.KEYBOARD_ARROW_DOWN.equals(g);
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
        maxW *= 0.98f; // spare room: the font is measured slightly differently when drawn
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
        if (inline) return inlineLabelPx(d, w, h, false, new boolean[1]);
        boolean hasTop = photo != null || appIcon != null || initials != null || (icon != null && !icon.isEmpty());
        float s = fit(labelPaint, label, w - 24 * d, labelDp * d * Prefs.textScale / 100f, 12 * d);
        return Math.min(s, h * (hasTop ? 0.24f : 0.5f));
    }

    /** Keeps buttons that sit together (e.g. Previous / Next) on one label size, after every layout. */
    static void matchLabels(BigButton... group) {
        final java.util.List<BigButton> list = new java.util.ArrayList<BigButton>();
        for (BigButton b : group) if (b != null) list.add(b);
        View.OnLayoutChangeListener l = new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (r - l == or - ol && b - t == ob - ot) return;
                v.post(new Runnable() {
                    @Override
                    public void run() {
                        sameLabelSize(list);
                    }
                });
            }
        };
        for (BigButton b : list) b.addOnLayoutChangeListener(l);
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
