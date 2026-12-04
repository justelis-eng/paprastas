package lt.justas.paprastas;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** All photos on the phone, newest first. Big ◀ / ▶ buttons, no swiping. */
public class PhotosActivity extends Activity {

    private ImageView image;
    private TextView counter, message;
    private BigButton prev, next, zoomIn, zoomOut;
    private TextView zoomHint;
    private Bitmap current;
    private int zoomLevel;
    private float focusX, focusY, curScale, curTx, curTy;

    private long[] ids = new long[0];
    private int[] rotations = new int[0];
    private int index;
    private volatile int generation;
    private boolean loaded;
    private boolean askedPermission;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.load(this);

        FrameLayout root = Ui.root(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout imageBox = new FrameLayout(this);
        image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.MATRIX);
        image.setOnTouchListener(new View.OnTouchListener() {
            private long downAt;
            private float dx, dy;

            @Override
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                    downAt = e.getEventTime();
                    dx = e.getX();
                    dy = e.getY();
                } else if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                    if (zoomLevel > 0 && e.getEventTime() - downAt <= Prefs.maxTapMs) moveFocusTo(dx, dy);
                }
                return true;
            }
        });
        image.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                applyMatrix();
            }
        });
        imageBox.addView(image, new FrameLayout.LayoutParams(-1, -1));
        zoomHint = Ui.text(this, "Palieskite vietą, kurią norite pamatyti", 20, Color.WHITE, false);
        zoomHint.setBackground(Ui.pill(this, 0xAA000000));
        int zp = Ui.dp(this, 8);
        zoomHint.setPadding(zp * 2, zp, zp * 2, zp);
        zoomHint.setVisibility(View.GONE);
        imageBox.addView(zoomHint, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        counter = Ui.text(this, "", 20, Color.WHITE, false);
        counter.setBackground(Ui.pill(this, 0x88000000));
        int cp = Ui.dp(this, 6);
        counter.setPadding(cp * 2, cp, cp * 2, cp);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        clp.topMargin = Ui.dp(this, 28);
        imageBox.addView(counter, clp);
        message = Ui.text(this, "", 28, Theme.text, true);
        message.setVisibility(View.GONE);
        imageBox.addView(message, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        col.addView(imageBox, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        int edge = Ui.dp(this, Prefs.edgeDp);
        int gap = Ui.dp(this, 12);
        controls.setPadding(edge, gap, edge, edge);
        col.addView(controls, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        prev = new BigButton(this).set(Icons.CHEVRON_LEFT, "Ankstesnė", Ui.PURPLE, Color.WHITE).sizes(54, 26);
        prev.onTap(new BigButton.Action() {
            @Override
            public void run() {
                if (index > 0) {
                    index--;
                    show();
                }
            }
        });
        next = new BigButton(this).set(Icons.CHEVRON_RIGHT, "Kita", Ui.PURPLE, Color.WHITE).sizes(54, 26);
        next.onTap(new BigButton.Action() {
            @Override
            public void run() {
                if (index < ids.length - 1) {
                    index++;
                    show();
                }
            }
        });
        row.addView(prev, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, -1, 1f);
        nlp.leftMargin = gap;
        row.addView(next, nlp);
        controls.addView(row, new LinearLayout.LayoutParams(-1, Ui.dp(this, 120)));

        LinearLayout zoomRow = new LinearLayout(this);
        zoomRow.setOrientation(LinearLayout.HORIZONTAL);
        zoomOut = new BigButton(this).set(Icons.ZOOM_OUT, "Mažinti", Ui.GREY, Color.WHITE).sizes(34, 24).inline(true);
        zoomOut.onTap(new BigButton.Action() {
            @Override
            public void run() {
                setZoom(zoomLevel - 1);
            }
        });
        zoomIn = new BigButton(this).set(Icons.ZOOM_IN, "Didinti", Ui.GREY, Color.WHITE).sizes(34, 24).inline(true);
        zoomIn.onTap(new BigButton.Action() {
            @Override
            public void run() {
                setZoom(zoomLevel + 1);
            }
        });
        zoomRow.addView(zoomOut, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams zl = new LinearLayout.LayoutParams(0, -1, 1f);
        zl.leftMargin = gap;
        zoomRow.addView(zoomIn, zl);
        LinearLayout.LayoutParams zrl = new LinearLayout.LayoutParams(-1, Ui.dp(this, 84));
        zrl.topMargin = gap;
        controls.addView(zoomRow, zrl);

        BigButton back = new BigButton(this).set(Icons.ARROW_BACK, "Grįžti", Ui.GREY, Color.WHITE).inline(true);
        back.onTap(new BigButton.Action() {
            @Override
            public void run() {
                finish();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 76));
        blp.topMargin = gap;
        controls.addView(back, blp);

        BigButton.matchLabels(prev, next);
        BigButton.matchLabels(zoomOut, zoomIn);

        setContentView(root);
        prev.setEnabled(false);
        next.setEnabled(false);
        updateZoomButtons();
    }

    // ---------------------------------------------------------------- zoom

    private static final float[] ZOOMS = {1f, 1.5f, 2f, 3f, 4f};

    private void setZoom(int level) {
        if (current == null) return;
        level = Math.max(0, Math.min(ZOOMS.length - 1, level));
        if (level == 0) {
            focusX = current.getWidth() / 2f;
            focusY = current.getHeight() / 2f;
        }
        zoomLevel = level;
        applyMatrix();
        updateZoomButtons();
    }

    private void updateZoomButtons() {
        zoomOut.setEnabled(current != null && zoomLevel > 0);
        zoomIn.setEnabled(current != null && zoomLevel < ZOOMS.length - 1);
        zoomHint.setVisibility(current != null && zoomLevel > 0 ? View.VISIBLE : View.GONE);
    }

    /** Fits the photo, scales it by the zoom level around the focus point, keeps the edges on screen. */
    private void applyMatrix() {
        if (current == null) return;
        float vw = image.getWidth(), vh = image.getHeight();
        if (vw <= 0 || vh <= 0) return;
        float bw = current.getWidth(), bh = current.getHeight();
        float s = Math.min(vw / bw, vh / bh) * ZOOMS[zoomLevel];
        float dw = bw * s, dh = bh * s;
        float tx = dw <= vw ? (vw - dw) / 2f : Math.max(vw - dw, Math.min(0, vw / 2f - focusX * s));
        float ty = dh <= vh ? (vh - dh) / 2f : Math.max(vh - dh, Math.min(0, vh / 2f - focusY * s));
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(s, s);
        m.postTranslate(tx, ty);
        image.setImageMatrix(m);
        curScale = s;
        curTx = tx;
        curTy = ty;
    }

    /** Tap on the zoomed photo: show that spot in the middle. */
    private void moveFocusTo(float x, float y) {
        if (current == null || curScale <= 0) return;
        focusX = Math.max(0, Math.min(current.getWidth(), (x - curTx) / curScale));
        focusY = Math.max(0, Math.min(current.getHeight(), (y - curTy) / curScale));
        applyMatrix();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.immersive(this);
        if (!loaded) checkAndLoad();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.immersive(this);
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private String permission() {
        return Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES"
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private void checkAndLoad() {
        if (checkSelfPermission(permission()) != PackageManager.PERMISSION_GRANTED) {
            showMessage("Trūksta leidimo.\nPaprašykite pagalbos.");
            return;
        }
        loaded = true;
        showMessage("…");
        worker.execute(new Runnable() {
            @Override
            public void run() {
                final long[] foundIds;
                final int[] foundRot;
                Cursor c = null;
                try {
                    c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            new String[]{MediaStore.Images.Media._ID, MediaStore.Images.ImageColumns.ORIENTATION},
                            null, null,
                            MediaStore.Images.Media.DATE_ADDED + " DESC, " + MediaStore.Images.Media._ID + " DESC");
                    int n = c == null ? 0 : c.getCount();
                    foundIds = new long[n];
                    foundRot = new int[n];
                    for (int i = 0; i < n && c.moveToNext(); i++) {
                        foundIds[i] = c.getLong(0);
                        foundRot[i] = c.isNull(1) ? 0 : c.getInt(1);
                    }
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            showMessage("Nepavyko atidaryti");
                        }
                    });
                    return;
                } finally {
                    if (c != null) c.close();
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        ids = foundIds;
                        rotations = foundRot;
                        index = 0;
                        show();
                    }
                });
            }
        });
    }

    private void show() {
        if (ids.length == 0) {
            image.setImageDrawable(null);
            current = null;
            updateZoomButtons();
            counter.setVisibility(View.GONE);
            prev.setEnabled(false);
            next.setEnabled(false);
            showMessage("Nuotraukų nėra");
            return;
        }
        counter.setVisibility(View.VISIBLE);
        counter.setText((index + 1) + " iš " + ids.length);
        prev.setEnabled(index > 0);
        next.setEnabled(index < ids.length - 1);

        final int gen = ++generation;
        final long id = ids[index];
        final int rot = rotations[index];
        final int tw = image.getWidth() > 0 ? image.getWidth() : getResources().getDisplayMetrics().widthPixels;
        final int th = image.getHeight() > 0 ? image.getHeight() : getResources().getDisplayMetrics().heightPixels;
        worker.execute(new Runnable() {
            @Override
            public void run() {
                if (gen != generation) return;
                final Bitmap b = decode(id, rot, tw, th);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != generation || isDestroyed()) return;
                        image.setImageBitmap(b);
                        current = b;
                        zoomLevel = 0;
                        if (b != null) {
                            focusX = b.getWidth() / 2f;
                            focusY = b.getHeight() / 2f;
                        }
                        applyMatrix();
                        updateZoomButtons();
                        if (b == null) showMessage("Nepavyko atidaryti");
                        else message.setVisibility(View.GONE);
                    }
                });
            }
        });
    }

    private Bitmap decode(long id, int rot, int tw, int th) {
        try {
            ContentResolver cr = getContentResolver();
            Uri u = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = cr.openInputStream(u);
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            int w = o.outWidth, h = o.outHeight;
            if (w <= 0 || h <= 0) return null;
            if (rot == 90 || rot == 270) {
                int t = w;
                w = h;
                h = t;
            }
            int sample = 1;
            while (w / (sample * 2) >= tw && h / (sample * 2) >= th) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            in = cr.openInputStream(u);
            Bitmap b = BitmapFactory.decodeStream(in, null, o2);
            in.close();
            if (b == null) return null;
            if (rot != 0) {
                Matrix m = new Matrix();
                m.postRotate(rot);
                Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
                if (r != b) b.recycle();
                b = r;
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private void showMessage(String s) {
        message.setText(s);
        message.setVisibility(View.VISIBLE);
    }
}
