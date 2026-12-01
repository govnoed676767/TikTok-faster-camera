package com.ardent.fastercamera;

import android.Manifest;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FallbackStrategy;
import androidx.camera.video.MediaStoreOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.Executor;

public class MainActivity extends AppCompatActivity {

    private PreviewView previewView;
    private VideoCapture<Recorder> videoCapture;
    private Recording recording;
    private CameraSelector cameraSelector =
            CameraSelector.DEFAULT_BACK_CAMERA;

    private Button recordButton;
    private TextView durationText;
    private int duration = 15;
    private boolean isRecording = false;

    private Executor executor;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable autoStop;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        executor = ContextCompat.getMainExecutor(this);

        createInterface();

        boolean cam = ContextCompat.checkSelfPermission(
                this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED;
        boolean mic = ContextCompat.checkSelfPermission(
                this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED;

        if (cam && mic) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{
                            Manifest.permission.CAMERA,
                            Manifest.permission.RECORD_AUDIO
                    },
                    100
            );
        }
    }

    private GradientDrawable glassBackground() {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.argb(65, 255, 255, 255));
        shape.setCornerRadius(50);
        shape.setStroke(2, Color.argb(100, 255, 255, 255));
        return shape;
    }

    private Button makeButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(Color.WHITE);
        button.setTextSize(14);
        button.setBackground(glassBackground());
        return button;
    }

    private void createInterface() {

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        previewView = new PreviewView(this);
        root.addView(previewView,
                new FrameLayout.LayoutParams(-1, -1));

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setPadding(20, 45, 20, 25);

        FrameLayout.LayoutParams mainParams =
                new FrameLayout.LayoutParams(-1, -1);

        root.addView(main, mainParams);

        TextView title = new TextView(this);
        title.setText("FASTER CAMERA");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);

        main.addView(title);

        View spacer = new View(this);
        main.addView(spacer,
                new LinearLayout.LayoutParams(1, 0, 1));

        LinearLayout durations = new LinearLayout(this);
        durations.setGravity(Gravity.CENTER);

        int[] values = {15, 60, 180};

        for (int value : values) {
            Button button = makeButton(
                    value == 180 ? "3 мин" : value + " сек"
            );

            button.setOnClickListener(v -> {
                if (!isRecording) {
                    duration = value;
                    durationText.setText("Длительность: " +
                            (value == 180 ? "3 мин" : value + " сек"));
                }
            });

            durations.addView(button);
        }

        main.addView(durations);

        durationText = new TextView(this);
        durationText.setText("Длительность: 15 сек");
        durationText.setTextColor(Color.WHITE);
        durationText.setGravity(Gravity.CENTER);
        durationText.setPadding(0, 15, 0, 15);

        main.addView(durationText);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setOrientation(LinearLayout.HORIZONTAL);

        Button switchButton = makeButton("↻");

        switchButton.setOnClickListener(v -> {
            if (isRecording) return;
            cameraSelector =
                    cameraSelector == CameraSelector.DEFAULT_BACK_CAMERA
                            ? CameraSelector.DEFAULT_FRONT_CAMERA
                            : CameraSelector.DEFAULT_BACK_CAMERA;

            startCamera();
        });

        recordButton = makeButton("●");
        recordButton.setTextSize(28);

        recordButton.setOnClickListener(v -> {
            if (isRecording) {
                stopRecording();
            } else {
                startRecording();
            }
        });

        Button galleryButton = makeButton("▣");
        galleryButton.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    "video/*"
            );
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(this,
                        "Галерея не найдена",
                        Toast.LENGTH_SHORT).show();
            }
        });

        controls.addView(switchButton);
        controls.addView(recordButton);
        controls.addView(galleryButton);

        main.addView(controls);

        setContentView(root);
    }

    private void startCamera() {

        ListenableFuture<ProcessCameraProvider> future =
                ProcessCameraProvider.getInstance(this);

        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(
                        previewView.getSurfaceProvider()
                );

                Recorder recorder = new Recorder.Builder()
                        .setQualitySelector(
                                QualitySelector.from(
                                        Quality.HD,
                                        FallbackStrategy
                                                .lowerQualityOrHigherThan(
                                                        Quality.SD
                                                )
                                )
                        ).build();

                videoCapture = VideoCapture.withOutput(recorder);

                provider.unbindAll();

                provider.bindToLifecycle(
                        this,
                        cameraSelector,
                        preview,
                        videoCapture
                );

            } catch (Exception e) {
                Toast.makeText(this,
                        "Не удалось запустить камеру",
                        Toast.LENGTH_SHORT).show();
            }
        }, executor);
    }

    private void startRecording() {

        if (videoCapture == null) return;

        ContentValues values = new ContentValues();
        values.put(
                MediaStore.MediaColumns.DISPLAY_NAME,
                "FasterCamera_" +
                        System.currentTimeMillis() + ".mp4"
        );
        values.put(
                MediaStore.MediaColumns.MIME_TYPE,
                "video/mp4"
        );
        values.put(
                MediaStore.Video.Media.RELATIVE_PATH,
                "Movies/FasterCamera"
        );

        MediaStoreOutputOptions output =
                new MediaStoreOutputOptions.Builder(
                        getContentResolver(),
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                ).setContentValues(values).build();

        recording = videoCapture.getOutput()
                .prepareRecording(this, output)
                .withAudioEnabled()
                .start(executor, event -> {

                    if (event instanceof VideoRecordEvent.Finalize) {
                        VideoRecordEvent.Finalize result =
                                (VideoRecordEvent.Finalize) event;

                        isRecording = false;
                        recordButton.setText("●");

                        if (!result.hasError()) {
                            Toast.makeText(this,
                                    "Видео сохранено!",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });

        isRecording = true;
        recordButton.setText("■");

        autoStop = () -> {
            if (isRecording) stopRecording();
        };
        handler.postDelayed(autoStop, duration * 1000L);
    }

    private void stopRecording() {
        if (autoStop != null) {
            handler.removeCallbacks(autoStop);
            autoStop = null;
        }
        if (recording != null) {
            recording.stop();
            recording = null;
        }
        isRecording = false;
        recordButton.setText("●");
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults
        );

        boolean allGranted = grantResults.length >= 2
                && grantResults[0] == PackageManager.PERMISSION_GRANTED
                && grantResults[1] == PackageManager.PERMISSION_GRANTED;

        if (requestCode == 100 && allGranted) {
            startCamera();
        } else {
            Toast.makeText(this,
                    "Нужен доступ к камере и микрофону",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        if (autoStop != null) handler.removeCallbacks(autoStop);
        if (recording != null) {
            recording.stop();
        }
        super.onDestroy();
    }
                  }
