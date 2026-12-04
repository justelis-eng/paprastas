package lt.justas.paprastas;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureFailure;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaActionSound;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.OrientationEventListener;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/** Back camera only: preview on top, one huge shutter button, volume keys also take a photo. */
public class CameraActivity extends Activity implements TextureView.SurfaceTextureListener {

    private TextureView preview;
    private TextView message;
    private CameraManager cameraManager;

    private HandlerThread bgThread;
    private Handler bg;
    private final Handler ui = new Handler();

    private volatile CameraDevice device;
    private volatile CameraCaptureSession session;
    private volatile ImageReader reader;
    private volatile boolean resumed;
    private volatile boolean busy;
    private volatile int deviceOrientation;
    private volatile int openGeneration;
    private volatile boolean opening;
    private boolean askedPermission;

    private Size previewSize;
    private int sensorOrientation = 90;
    private boolean afContinuous;

    private OrientationEventListener orientation;
    private MediaActionSound sound;

    private final Runnable hideMessage = new Runnable() {
        @Override
        public void run() {
            message.setVisibility(View.GONE);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.load(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);

        bgThread = new HandlerThread("camera");
        bgThread.start();
        bg = new Handler(bgThread.getLooper());

        int screenW = getResources().getDisplayMetrics().widthPixels;

        FrameLayout root = Ui.root(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // Preview, 3:4 portrait, full width
        FrameLayout previewBox = new FrameLayout(this);
        preview = new TextureView(this);
        preview.setSurfaceTextureListener(this);
        previewBox.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        message = Ui.text(this, "", 30, Color.WHITE, true);
        message.setBackground(Ui.card(this, 0xCC000000, 22));
        int mp = Ui.dp(this, 16);
        message.setPadding(mp, mp, mp, mp);
        message.setVisibility(View.GONE);
        previewBox.addView(message, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        col.addView(previewBox, new LinearLayout.LayoutParams(screenW, screenW * 4 / 3));

        // Controls
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        int edge = Ui.dp(this, Prefs.edgeDp);
        controls.setPadding(edge, Ui.dp(this, 12), edge, edge);
        col.addView(controls, new LinearLayout.LayoutParams(-1, 0, 1f));

        BigButton shutter = new BigButton(this).set(Icons.PHOTO_CAMERA, "Fotografuoti", Ui.BLUE, Color.WHITE);
        shutter.onTap(new BigButton.Action() {
            @Override
            public void run() {
                takePhoto();
            }
        });
        controls.addView(shutter, new LinearLayout.LayoutParams(-1, 0, 2f));

        BigButton back = new BigButton(this).set(Icons.ARROW_BACK, "Grįžti", Ui.GREY, Color.WHITE).inline(true);
        back.onTap(new BigButton.Action() {
            @Override
            public void run() {
                finish();
            }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, 0, 1f);
        bp.topMargin = Ui.dp(this, 12);
        controls.addView(back, bp);

        setContentView(root);

        orientation = new OrientationEventListener(this) {
            @Override
            public void onOrientationChanged(int o) {
                if (o == ORIENTATION_UNKNOWN) return;
                deviceOrientation = ((o + 45) / 90 * 90) % 360;
            }
        };
        sound = new MediaActionSound();
        sound.load(MediaActionSound.SHUTTER_CLICK);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.immersive(this);
        resumed = true;
        busy = false;
        if (orientation.canDetectOrientation()) orientation.enable();
        if (preview.isAvailable()) openCamera();
    }

    @Override
    protected void onPause() {
        resumed = false;
        closeCamera();
        orientation.disable();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(hideMessage);
        if (sound != null) sound.release();
        bgThread.quitSafely();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.immersive(this);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (event.getRepeatCount() == 0) takePhoto();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return true;
        return super.onKeyUp(keyCode, event);
    }

    // ---------------------------------------------------------------- TextureView

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        if (resumed) openCamera();
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {}

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture st) {}

    // ---------------------------------------------------------------- camera

    private void openCamera() {
        if (device != null || opening) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            showMessage("Trūksta leidimo.\nPaprašykite pagalbos.", 0);
            return;
        }
        try {
            String id = null;
            CameraCharacteristics ch = null;
            for (String cid : cameraManager.getCameraIdList()) {
                CameraCharacteristics c = cameraManager.getCameraCharacteristics(cid);
                Integer facing = c.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    id = cid;
                    ch = c;
                    break;
                }
            }
            if (id == null) {
                showMessage("Kamera nepasiekiama", 0);
                return;
            }
            Integer so = ch.get(CameraCharacteristics.SENSOR_ORIENTATION);
            sensorOrientation = so == null ? 90 : so;
            StreamConfigurationMap map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size jpeg = pick(map.getOutputSizes(ImageFormat.JPEG), Integer.MAX_VALUE);
            previewSize = pick(map.getOutputSizes(SurfaceTexture.class), 1920);
            int[] af = ch.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
            afContinuous = false;
            if (af != null) {
                for (int m : af) {
                    if (m == CameraCharacteristics.CONTROL_AF_MODE_CONTINUOUS_PICTURE) afContinuous = true;
                }
            }
            ImageReader r = ImageReader.newInstance(jpeg.getWidth(), jpeg.getHeight(), ImageFormat.JPEG, 2);
            r.setOnImageAvailableListener(onImage, bg);
            reader = r;
            opening = true;
            final int gen = ++openGeneration;
            cameraManager.openCamera(id, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice d) {
                    if (gen != openGeneration || !resumed) {
                        d.close();
                        return;
                    }
                    opening = false;
                    device = d;
                    startPreview();
                }

                @Override
                public void onDisconnected(CameraDevice d) {
                    d.close();
                    if (device == d) device = null;
                    opening = false;
                }

                @Override
                public void onError(CameraDevice d, int error) {
                    d.close();
                    if (device == d) device = null;
                    opening = false;
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            showMessage("Kamera nepasiekiama", 0);
                        }
                    });
                }
            }, bg);
        } catch (Exception e) {
            opening = false;
            showMessage("Kamera nepasiekiama", 0);
        }
    }

    /** Largest 4:3 size not wider than maxW; otherwise the largest size not wider than maxW. */
    private static Size pick(Size[] sizes, int maxW) {
        Size best = null, any = null;
        for (Size s : sizes) {
            if (s.getWidth() > maxW) continue;
            long area = (long) s.getWidth() * s.getHeight();
            if (any == null || area > (long) any.getWidth() * any.getHeight()) any = s;
            boolean fourThree = s.getWidth() * 3 == s.getHeight() * 4;
            if (fourThree && (best == null || area > (long) best.getWidth() * best.getHeight())) best = s;
        }
        if (best != null) return best;
        if (any != null) return any;
        return sizes[0];
    }

    private void startPreview() {
        try {
            CameraDevice d = device;
            ImageReader r = reader;
            SurfaceTexture st = preview.getSurfaceTexture();
            if (d == null || r == null || st == null) return;
            st.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
            Surface surface = new Surface(st);
            final CaptureRequest.Builder b = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            b.addTarget(surface);
            d.createCaptureSession(Arrays.asList(surface, r.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession s) {
                    if (device == null || !resumed) {
                        s.close();
                        return;
                    }
                    session = s;
                    try {
                        b.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                        if (afContinuous) {
                            b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                        }
                        s.setRepeatingRequest(b.build(), null, bg);
                    } catch (Exception ignored) {
                    }
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession s) {
                    ui.post(new Runnable() {
                        @Override
                        public void run() {
                            showMessage("Kamera nepasiekiama", 0);
                        }
                    });
                }
            }, bg);
        } catch (Exception ignored) {
        }
    }

    private void takePhoto() {
        CameraDevice d = device;
        CameraCaptureSession s = session;
        ImageReader r = reader;
        if (d == null || s == null || r == null || busy) return;
        busy = true;
        try {
            CaptureRequest.Builder c = d.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            c.addTarget(r.getSurface());
            c.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
            if (afContinuous) c.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            c.set(CaptureRequest.JPEG_ORIENTATION, (sensorOrientation + deviceOrientation) % 360);
            c.set(CaptureRequest.JPEG_QUALITY, (byte) 95);
            s.capture(c.build(), new CameraCaptureSession.CaptureCallback() {
                @Override
                public void onCaptureFailed(CameraCaptureSession cs, CaptureRequest req, CaptureFailure f) {
                    busy = false;
                }
            }, bg);
            sound.play(MediaActionSound.SHUTTER_CLICK);
            // short white blink so she sees the photo was taken
            preview.setAlpha(0.3f);
            preview.animate().alpha(1f).setDuration(250).start();
        } catch (Exception e) {
            busy = false;
        }
    }

    private final ImageReader.OnImageAvailableListener onImage = new ImageReader.OnImageAvailableListener() {
        @Override
        public void onImageAvailable(ImageReader r) {
            byte[] bytes = null;
            Image img = null;
            try {
                img = r.acquireNextImage();
                ByteBuffer buf = img.getPlanes()[0].getBuffer();
                bytes = new byte[buf.remaining()];
                buf.get(bytes);
            } catch (Exception ignored) {
            } finally {
                if (img != null) img.close();
            }
            final boolean ok = bytes != null && save(bytes);
            ui.post(new Runnable() {
                @Override
                public void run() {
                    busy = false;
                    showMessage(ok ? Icons.CHECK + " Išsaugota" : "Nepavyko išsaugoti", 1500);
                }
            });
        }
    };

    private boolean save(byte[] bytes) {
        ContentResolver cr = getContentResolver();
        Uri uri = null;
        try {
            long now = System.currentTimeMillis();
            String name = "IMG_" + new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(new Date(now)) + ".jpg";
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
            v.put(MediaStore.Images.ImageColumns.DATE_TAKEN, now);
            v.put("relative_path", "DCIM/Camera");
            v.put("is_pending", 1);
            uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) return false;
            OutputStream os = cr.openOutputStream(uri);
            try {
                os.write(bytes);
            } finally {
                os.close();
            }
            ContentValues done = new ContentValues();
            done.put("is_pending", 0);
            cr.update(uri, done, null, null);
            return true;
        } catch (Exception e) {
            if (uri != null) {
                try {
                    cr.delete(uri, null, null);
                } catch (Exception ignored) {
                }
            }
            return false;
        }
    }

    private void closeCamera() {
        openGeneration++;
        opening = false;
        busy = false;
        try {
            if (session != null) session.close();
        } catch (Exception ignored) {
        }
        session = null;
        try {
            if (device != null) device.close();
        } catch (Exception ignored) {
        }
        device = null;
        try {
            if (reader != null) reader.close();
        } catch (Exception ignored) {
        }
        reader = null;
    }

    private void showMessage(String text, int ms) {
        message.setText(Icons.styled(this, text));
        message.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideMessage);
        if (ms > 0) ui.postDelayed(hideMessage, ms);
    }
}
