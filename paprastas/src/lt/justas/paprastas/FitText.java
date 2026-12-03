package lt.justas.paprastas;

import android.content.Context;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** Single-line text that shrinks (maxDp → minDp) to fit its width instead of wrapping. */
class FitText extends TextView {
    private final float maxDp, minDp;

    FitText(Context c, float maxDp, float minDp, int color, boolean bold) {
        super(c);
        this.maxDp = maxDp;
        this.minDp = minDp;
        setSingleLine(true);
        setEllipsize(TextUtils.TruncateAt.END);
        setIncludeFontPadding(false);
        setTextColor(color);
        setGravity(Gravity.CENTER_VERTICAL);
        if (bold) setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        super.setTextSize(TypedValue.COMPLEX_UNIT_DIP, maxDp);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int avail = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        if (MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED && avail > 0) {
            float d = getResources().getDisplayMetrics().density;
            CharSequence t = getText();
            TextPaint p = new TextPaint(getPaint());
            float size = maxDp;
            while (size > minDp) {
                p.setTextSize(size * d);
                if (p.measureText(t, 0, t.length()) <= avail) break;
                size -= 1;
            }
            if (Math.abs(getTextSize() - size * d) > 0.5f) super.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        }
        super.onMeasure(widthSpec, heightSpec);
    }
}
