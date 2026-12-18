package az.salonqeyd.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;
import android.view.Surface;

import java.io.File;
import java.util.Collections;

/**
 * Salon kamerasını arxa planda fasiləsiz yazan xidmət.
 *
 * Video qısa hissələrə bölünür (1/3/5 dəq). Hər hissədən əvvəl qovluq ölçüsü limitə
 * salınır: lazım gələrsə, ən köhnə videolar silinir (dövri qeyd).
 */
public class RecorderService extends Service {
    static final String ACTION_START = "az.salonqeyd.app.START";
    static final String ACTION_STOP = "az.salonqeyd.app.STOP";

    static final int STATE_IDLE = 0;
    static final int STATE_STARTING = 1;
    static final int STATE_RECORDING = 2;

    // Interfeysin oxuduğu vəziyyət (xidmət və interfeys eyni prosesdədir).
    static volatile int state = STATE_IDLE;
    static volatile long startedAt = 0L; // SystemClock.elapsedRealtime()
    static volatile String lastError = null;
    static volatile String currentFile = null;

    private static final String TAG = "SalonQeyd";
    private static final String CHANNEL_ID = "salon_qeyd_rec";
    private static final int NOTIF_ID = 4201;
    private static final int VIDEO_BITRATE = 4_000_000;
    private static final int AUDIO_BITRATE = 128_000;
    private static final int MAX_RETRIES = 5;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Prefs prefs;
    private PowerManager.WakeLock wakeLock;
    private long sessionWallClock;
    private boolean foreground = false;
    private volatile boolean stopping = false;
    private volatile boolean stopRequested = false;

    private HandlerThread camThread;
    private Handler camHandler;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private MediaRecorder recorder;
    private File currentOut;

    private String camId;
    private Size size = new Size(1280, 720);
    private int sensorOrientation = 0;
    private int retries = 0;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new Prefs(this);
        sessionWallClock = System.currentTimeMillis();
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "salonqeyd:rec");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();

        if (ACTION_STOP.equals(action)) {
            if (!foreground || state == STATE_IDLE) {
                stopSelf();
                return START_NOT_STICKY;
            }
            stopAll(true);
            return START_NOT_STICKY;
        }

        // START və ya sistem tərəfindən yenidən başlatma (intent == null).
        if (!foreground && !goForeground()) {
            return START_NOT_STICKY;
        }
        if (intent == null && !prefs.wanted()) {
            finishService();
            return START_NOT_STICKY;
        }
        if (stopping || state != STATE_IDLE) {
            return START_STICKY; // artıq işləyir və ya dayanır
        }
        begin();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        stopping = true;
        final Handler h = camHandler;
        if (h != null) {
            h.post(() -> {
                finishSegment();
                closeCamera();
            });
        }
        if (camThread != null) {
            camThread.quitSafely();
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        state = STATE_IDLE;
        super.onDestroy();
    }

    // ------------------------------------------------------------------ başlatma

    private void begin() {
        stopping = false;
        retries = 0;
        lastError = null;
        currentFile = null;
        state = STATE_STARTING;
        prefs.setWanted(true);

        if (!has(Manifest.permission.CAMERA)) {
            fail("Kamera icazəsi verilməyib. Proqramı açıb icazə verin.");
            return;
        }
        camId = CameraHelper.pickId(this, prefs.source(), prefs.manualCameraId());
        if (camId == null) {
            fail("Kamera tapılmadı.");
            return;
        }
        size = CameraHelper.pickSize(this, camId);
        sensorOrientation = CameraHelper.sensorOrientation(this, camId);

        camThread = new HandlerThread("salon-cam");
        camThread.start();
        camHandler = new Handler(camThread.getLooper());
        camHandler.post(openRunnable);
    }

    private final Runnable openRunnable = new Runnable() {
        @Override
        public void run() {
            openCamera();
        }
    };

    private void openCamera() {
        if (stopping) {
            return;
        }
        try {
            CameraManager m = (CameraManager) getSystemService(CAMERA_SERVICE);
            m.openCamera(camId, stateCallback, camHandler);
        } catch (SecurityException e) {
            fail("Kamera icazəsi verilməyib.");
        } catch (Exception e) {
            retryOrFail("Kamera açıla bilmədi: " + e.getMessage());
        }
    }

    private final CameraDevice.StateCallback stateCallback = new CameraDevice.StateCallback() {
        @Override
        public void onOpened(CameraDevice device) {
            if (stopping) {
                device.close();
                return;
            }
            camera = device;
            startSegment();
        }

        @Override
        public void onDisconnected(CameraDevice device) {
            device.close();
            camera = null;
            retryOrFail("Kamera ilə əlaqə kəsildi");
        }

        @Override
        public void onError(CameraDevice device, int error) {
            device.close();
            camera = null;
            retryOrFail("Kamera xətası (kod " + error + ")");
        }
    };

    // ------------------------------------------------------------------ hissələr

    /** Kamera thread-ində çağırılır. */
    private void startSegment() {
        if (stopping || camera == null) {
            return;
        }
        try {
            File dir = Storage.dir(this);
            long segMs = prefs.segmentMinutes() * 60_000L;
            boolean audio = prefs.audio() && has(Manifest.permission.RECORD_AUDIO);

            // Bu hissə üçün yer saxla: limit - təxmini hissə ölçüsü.
            long estimate = (segMs / 1000L) * (VIDEO_BITRATE + (audio ? AUDIO_BITRATE : 0)) / 8L;
            long limit = prefs.limitMb() * 1024L * 1024L;
            Storage.trim(dir, Math.max(limit - estimate, 50L * 1024 * 1024));

            String prefix = prefs.source() == Prefs.SRC_DMS ? "DMS_" : "SALON_";
            final File out = new File(dir, Storage.newName(prefix));
            final MediaRecorder rec = buildRecorder(out, segMs, audio);
            currentOut = out;
            recorder = rec;

            final Surface surface = rec.getSurface();
            final CaptureRequest.Builder builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
            builder.addTarget(surface);

            camera.createCaptureSession(Collections.singletonList(surface),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(CameraCaptureSession s) {
                            if (stopping || camera == null || rec != recorder) {
                                s.close();
                                return;
                            }
                            session = s;
                            try {
                                s.setRepeatingRequest(builder.build(), null, camHandler);
                                rec.start();
                                if (state != STATE_RECORDING) {
                                    startedAt = SystemClock.elapsedRealtime();
                                    state = STATE_RECORDING;
                                }
                                retries = 0;
                                currentFile = out.getName();
                            } catch (Exception e) {
                                retryOrFail("Qeyd başlaya bilmədi: " + e.getMessage());
                            }
                        }

                        @Override
                        public void onConfigureFailed(CameraCaptureSession s) {
                            retryOrFail("Kamera sessiyası qurula bilmədi");
                        }
                    }, camHandler);
        } catch (Exception e) {
            retryOrFail("Qeyd hazırlana bilmədi: " + e.getMessage());
        }
    }

    private MediaRecorder buildRecorder(File out, long segMs, boolean audio) throws Exception {
        MediaRecorder r = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
        if (audio) {
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
        }
        r.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        r.setOutputFile(out.getAbsolutePath());
        r.setVideoEncodingBitRate(VIDEO_BITRATE);
        r.setVideoFrameRate(30);
        r.setVideoSize(size.getWidth(), size.getHeight());
        r.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        if (audio) {
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            r.setAudioEncodingBitRate(AUDIO_BITRATE);
            r.setAudioSamplingRate(44100);
        }
        r.setOrientationHint(sensorOrientation);
        r.setMaxDuration((int) segMs);
        r.setOnInfoListener((mr, what, extra) -> {
            if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED && mr == recorder) {
                camHandler.post(this::rotateSegment);
            }
        });
        r.setOnErrorListener((mr, what, extra) ->
                camHandler.post(() -> retryOrFail("Qeyd xətası (kod " + what + ")")));
        r.prepare();
        return r;
    }

    /** Cari hissə bitdi: bağla və dərhal növbətini başlat. */
    private void rotateSegment() {
        if (stopping) {
            return;
        }
        finishSegment();
        startSegment();
    }

    /** Sessiyanı və yazıcını bağlayır, fayl boşdursa silir. Kamera thread-ində çağırılır. */
    private void finishSegment() {
        final CameraCaptureSession s = session;
        session = null;
        final MediaRecorder r = recorder;
        recorder = null;
        final File out = currentOut;
        currentOut = null;

        if (s != null) {
            try {
                s.stopRepeating();
                s.abortCaptures();
            } catch (Exception ignored) {
            }
        }
        if (r != null) {
            try {
                r.stop();
            } catch (RuntimeException e) {
                // Avtomatik dayanıbsa və ya data yoxdursa; yalnız boş faylı sil.
                if (out != null && out.length() < 4096) {
                    out.delete();
                }
            }
            try {
                r.reset();
                r.release();
            } catch (Exception ignored) {
            }
        }
        if (s != null) {
            try {
                s.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void closeCamera() {
        if (camera != null) {
            try {
                camera.close();
            } catch (Exception ignored) {
            }
            camera = null;
        }
    }

    // ------------------------------------------------------------------ xətalar və dayandırma

    private void retryOrFail(String msg) {
        Log.w(TAG, msg);
        lastError = msg;
        finishSegment();
        closeCamera();
        if (stopping) {
            return;
        }
        retries++;
        if (retries > MAX_RETRIES) {
            lastError = msg + " (bir neçə cəhddən sonra dayandırıldı)";
            stopAll(true);
            return;
        }
        state = STATE_STARTING;
        camHandler.postDelayed(openRunnable, 3000);
    }

    private void fail(String msg) {
        Log.e(TAG, msg);
        lastError = msg;
        stopAll(true);
    }

    private void stopAll(boolean explicit) {
        if (stopRequested) {
            return;
        }
        stopRequested = true;
        stopping = true;
        if (explicit) {
            prefs.setWanted(false);
        }
        final Handler h = camHandler;
        if (h == null) {
            finishService();
            return;
        }
        h.removeCallbacks(openRunnable);
        h.post(() -> {
            finishSegment();
            closeCamera();
            main.post(this::finishService);
        });
    }

    private void finishService() {
        state = STATE_IDLE;
        foreground = false;
        try {
            stopForeground(true);
        } catch (Exception ignored) {
        }
        stopSelf();
    }

    // ------------------------------------------------------------------ bildiriş

    private boolean has(String permission) {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean goForeground() {
        try {
            createChannel();
            Notification n = buildNotification();
            if (Build.VERSION.SDK_INT >= 30) {
                int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
                if (prefs.audio() && has(Manifest.permission.RECORD_AUDIO)) {
                    type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                }
                startForeground(NOTIF_ID, n, type);
            } else {
                startForeground(NOTIF_ID, n);
            }
            foreground = true;
            return true;
        } catch (Exception e) {
            Log.e(TAG, "startForeground alınmadı", e);
            lastError = "Xidmət ön planda başlaya bilmədi: " + e.getMessage();
            state = STATE_IDLE;
            stopSelf();
            return false;
        }
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "Salon qeydi", NotificationManager.IMPORTANCE_LOW);
                nm.createNotificationChannel(ch);
            }
        }
    }

    private int piFlags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open, piFlags());
        Intent stop = new Intent(this, RecorderService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop, piFlags());

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat_rec)
                .setContentTitle("Salon Qeyd")
                .setContentText("Salon kamerası qeyd olunur")
                .setContentIntent(openPi)
                .setOngoing(true)
                .setShowWhen(true)
                .setWhen(sessionWallClock)
                .setUsesChronometer(true)
                .addAction(0, "Dayandır", stopPi);
        if (Build.VERSION.SDK_INT < 26) {
            b.setPriority(Notification.PRIORITY_LOW);
        }
        return b.build();
    }
}
