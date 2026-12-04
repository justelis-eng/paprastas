package lt.justas.paprastas;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.text.style.ReplacementSpan;

/** Material Symbols Rounded (filled), subset in assets/icons.ttf. Apache License 2.0, Google. */
final class Icons {
    static final String CALL = "\uf0d4";
    static final String PALETTE = "\ue40a";
    static final String HOME = "\ue9b2";
    static final String TOUCH_APP = "\ue913";
    static final String SYSTEM_UPDATE = "\uf2cd";
    static final String BACKUP = "\ue864";
    static final String RESTART_ALT = "\uf053";
    static final String APPS = "\ue5c3";
    static final String SEARCH = "\uef7a";
    static final String EXPAND_MORE = "\ue5cf";
    static final String EXPAND_LESS = "\ue5ce";
    static final String WALLPAPER = "\ue1bc";
    static final String DARK_MODE = "\ue51c";
    static final String LIGHT_MODE = "\ue518";
    static final String ADD_PHOTO_ALTERNATE = "\ue43e";
    static final String DELETE = "\ue92e";
    static final String TUNE = "\ue429";
    static final String CHAT = "\ue0c9";
    static final String PHOTO_CAMERA = "\ue412";
    static final String PHOTO_LIBRARY = "\ue413";
    static final String FLASHLIGHT_ON = "\uf00b";
    static final String FLASHLIGHT_OFF = "\uf00a";
    static final String PERSON = "\uf0d3";
    static final String GROUP = "\uea21";
    static final String HISTORY = "\ue8b3";
    static final String DIALPAD = "\ue0bc";
    static final String ARROW_BACK = "\ue5c4";
    static final String CHEVRON_LEFT = "\ue5cb";
    static final String CHEVRON_RIGHT = "\ue5cc";
    static final String CLOSE = "\ue5cd";
    static final String CHECK = "\ue668";
    static final String KEYBOARD_ARROW_UP = "\ue316";
    static final String KEYBOARD_ARROW_DOWN = "\ue313";
    static final String SORT_BY_ALPHA = "\ue053";
    static final String CALL_RECEIVED = "\ue0b5";
    static final String CALL_MADE = "\ue0b2";
    static final String CALL_MISSED = "\ue0b4";
    static final String BLOCK = "\uf08c";
    static final String NOTIFICATIONS = "\ue7f5";
    static final String BACKSPACE = "\ue14a";
    static final String ADD = "\ue145";
    static final String REMOVE = "\ue15b";
    static final String ZOOM_IN = "\ue8ff";
    static final String ZOOM_OUT = "\ue900";
    static final String BATTERY_FULL = "\ue1a5";
    static final String BATTERY_CHARGING_FULL = "\ue1a3";
    static final String BATTERY_ALERT = "\ue19c";
    static final String BATTERY_0_BAR = "\uebdc";
    static final String BATTERY_1_BAR = "\uf09c";
    static final String BATTERY_2_BAR = "\uf09d";
    static final String BATTERY_3_BAR = "\uf09e";
    static final String BATTERY_4_BAR = "\uf09f";
    static final String BATTERY_5_BAR = "\uf0a0";
    static final String BATTERY_6_BAR = "\uf0a1";
    static final String BOLT = "\uea0b";
    static final String SUNNY = "\ue81a";
    static final String CLEAR_NIGHT = "\uf159";
    static final String PARTLY_CLOUDY_DAY = "\uf172";
    static final String PARTLY_CLOUDY_NIGHT = "\uf174";
    static final String CLOUD = "\uf15c";
    static final String FOGGY = "\ue818";
    static final String RAINY = "\uf176";
    static final String RAINY_LIGHT = "\uf61e";
    static final String RAINY_HEAVY = "\uf61f";
    static final String WEATHER_SNOWY = "\ue2cd";
    static final String SNOWING = "\ue80f";
    static final String THUNDERSTORM = "\uebdb";
    static final String AC_UNIT = "\ueb3b";
    static final String WARNING = "\uf083";
    static final String CALL_END = "\uf0bc";
    static final String PHONE_IN_TALK = "\ue61d";
    static final String CONTACTS = "\ue0ba";
    static final String SCHEDULE = "\uefd6";
    static final String MAIL = "\ue159";
    static final String SMS = "\ue625";
    static final String IMAGE = "\ue3f4";
    static final String PHOTO = "\ue693";

    private static Typeface tf;

    private Icons() {}

    static Typeface typeface(Context c) {
        if (tf == null) {
            try {
                tf = Typeface.createFromAsset(c.getApplicationContext().getAssets(), "icons.ttf");
            } catch (Exception e) {
                tf = Typeface.DEFAULT;
            }
        }
        return tf;
    }

    static boolean isSymbol(String s) {
        return s != null && s.length() == 1 && s.charAt(0) >= '\ue000' && s.charAt(0) <= '\uf8ff';
    }

    /** Text where every icon character is drawn with the icon font, sized and lowered to sit with the words. */
    static CharSequence styled(Context c, CharSequence text) {
        if (text == null) return "";
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        for (int i = 0; i < sb.length(); i++) {
            char ch = sb.charAt(i);
            if (ch >= '\ue000' && ch <= '\uf8ff') {
                sb.setSpan(new IconSpan(typeface(c)), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return sb;
    }

    /**
     * Draws one icon inline with text, 1.2× the text size, centred on the capital letters.
     * A ReplacementSpan so the icon font's tall line metrics never change the line height.
     */
    static final class IconSpan extends ReplacementSpan {
        private final Typeface face;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect bounds = new Rect();

        IconSpan(Typeface face) {
            this.face = face;
        }

        @Override
        public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            if (fm != null) {
                Paint.FontMetricsInt pf = paint.getFontMetricsInt();
                fm.top = pf.top;
                fm.ascent = pf.ascent;
                fm.descent = pf.descent;
                fm.bottom = pf.bottom;
                fm.leading = pf.leading;
            }
            return Math.round(paint.getTextSize() * 1.2f);
        }

        @Override
        public void draw(Canvas c, CharSequence text, int start, int end, float x, int top, int y, int bottom,
                         Paint paint) {
            float size = paint.getTextSize() * 1.2f;
            p.set(paint);
            p.setTypeface(face);
            p.setTextSize(size);
            p.setTextAlign(Paint.Align.CENTER);
            String g = text.subSequence(start, end).toString();
            p.getTextBounds(g, 0, g.length(), bounds);
            float centre = y - paint.getTextSize() * 0.36f;
            c.drawText(g, x + size / 2f, centre - bounds.exactCenterY(), p);
        }
    }
}
