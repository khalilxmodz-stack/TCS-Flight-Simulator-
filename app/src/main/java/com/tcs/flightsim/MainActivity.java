package com.tcs.flightsim;

import android.app.Activity;
import android.graphics.Matrix;
import android.os.Bundle;
import android.util.Log;
import android.view.Choreographer;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import com.google.android.filament.Engine;
import com.google.android.filament.Skybox;
import com.google.android.filament.TransformManager;
import com.google.android.filament.android.UiHelper;
import com.google.android.filament.utils.ModelViewer;
import com.google.android.filament.utils.Utils;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;

/**
 * First playable Java build: renders the repository's MiG-25PD GLB and overlays
 * a multi-touch flight HUD with throttle, pitch, roll, gear and camera controls.
 */
public final class MainActivity extends Activity implements FlightHudView.Listener {
    private static final String TAG = "TCSFlightSim";
    private static final String AIRCRAFT_ASSET = "mikoyan_mig-25pd_ussr.glb";

    static {
        // Loads Filament's JNI libraries before any rendering objects are created.
        Utils.init();
    }

    private final FlightModel flightModel = new FlightModel();
    private final Choreographer.FrameCallback frameCallback = this::doFrame;

    private TextureView textureView;
    private FlightHudView hud;
    private ModelViewer modelViewer;
    private Skybox skybox;

    private boolean frameLoopRunning;
    private boolean modelConfigured;
    private boolean wideCamera;
    private long previousFrameNanos;

    private int rootTransformInstance = -1;
    private float[] baseAircraftTransform;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        );

        FrameLayout root = new FrameLayout(this);
        textureView = new TextureView(this);
        hud = new FlightHudView(this);
        hud.setListener(this);

        root.addView(textureView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        root.addView(hud, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        setContentView(root);

        Engine engine = Engine.create();
        UiHelper uiHelper = new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK);
        modelViewer = new ModelViewer(textureView, engine, uiHelper, null);

        // A simple sky gives the aircraft a readable silhouette before environment art is added.
        skybox = new Skybox.Builder()
                .color(0.36f, 0.58f, 0.78f, 1.0f)
                .build(engine);
        modelViewer.getScene().setSkybox(skybox);

        loadAircraftFromAssets();
        updateHud();
    }

    private void loadAircraftFromAssets() {
        Thread loader = new Thread(() -> {
            try (InputStream input = getAssets().open(AIRCRAFT_ASSET);
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[16 * 1024];
                int count;
                while ((count = input.read(chunk)) != -1) {
                    output.write(chunk, 0, count);
                }
                byte[] bytes = output.toByteArray();
                ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.length);
                buffer.put(bytes);
                buffer.flip();

                runOnUiThread(() -> {
                    if (isFinishing() || modelViewer == null) return;
                    modelViewer.loadModelGlb(buffer);
                    Log.i(TAG, "Loaded GLB asset: " + AIRCRAFT_ASSET + " (" + bytes.length + " bytes)");
                });
            } catch (Exception error) {
                Log.e(TAG, "Unable to load aircraft GLB", error);
                runOnUiThread(() -> {
                    if (hud != null) {
                        // Keep the HUD alive so the failure is visible in logcat too.
                        hud.setTelemetry(0f, 0f, 0f, 0f, 0f, 0f, 0f, true, false);
                    }
                });
            }
        }, "aircraft-glb-loader");
        loader.start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        startFrameLoop();
    }

    @Override
    protected void onPause() {
        stopFrameLoop();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopFrameLoop();
        if (modelViewer != null) {
            modelViewer.destroy();
            modelViewer = null;
        }
        super.onDestroy();
    }

    private void startFrameLoop() {
        if (!frameLoopRunning) {
            frameLoopRunning = true;
            previousFrameNanos = 0L;
            Choreographer.getInstance().postFrameCallback(frameCallback);
        }
    }

    private void stopFrameLoop() {
        frameLoopRunning = false;
        Choreographer.getInstance().removeFrameCallback(frameCallback);
    }

    private void doFrame(long frameTimeNanos) {
        if (!frameLoopRunning || modelViewer == null) return;

        float dt = previousFrameNanos == 0L
                ? 1f / 60f
                : (frameTimeNanos - previousFrameNanos) / 1_000_000_000f;
        previousFrameNanos = frameTimeNanos;
        dt = Math.max(0f, Math.min(dt, 0.05f));

        flightModel.update(dt);
        configureAircraftWhenReady();
        applyAircraftFlightAttitude();

        modelViewer.render(frameTimeNanos);
        updateHud();
        Choreographer.getInstance().postFrameCallback(frameCallback);
    }

    private void configureAircraftWhenReady() {
        if (modelConfigured || modelViewer.getAsset() == null
                || textureView.getWidth() <= 0 || textureView.getHeight() <= 0) {
            return;
        }

        try {
            modelViewer.resetToDefaultState();
            int rootEntity = modelViewer.getAsset().getRoot();
            TransformManager transformManager = modelViewer.getEngine().getTransformManager();
            rootTransformInstance = transformManager.getInstance(rootEntity);
            if (rootTransformInstance < 0) {
                Log.e(TAG, "GLB root entity has no transform component");
                return;
            }

            baseAircraftTransform = new float[16];
            transformManager.getTransform(rootTransformInstance, baseAircraftTransform);
            modelConfigured = true;
            updateCamera();
            Log.i(TAG, "Aircraft scene is ready for flight controls");
        } catch (Exception error) {
            Log.e(TAG, "Unable to initialize aircraft transform", error);
        }
    }

    private void applyAircraftFlightAttitude() {
        if (!modelConfigured || rootTransformInstance < 0 || baseAircraftTransform == null) return;

        float[] rotation = new float[16];
        float[] result = new float[16];
        Matrix.setIdentityM(rotation, 0);
        Matrix.rotateM(rotation, 0, flightModel.getHeadingDegrees(), 0f, 1f, 0f);
        Matrix.rotateM(rotation, 0, flightModel.getRollDegrees(), 0f, 0f, 1f);
        Matrix.rotateM(rotation, 0, flightModel.getPitchDegrees(), 1f, 0f, 0f);
        Matrix.multiplyMM(result, 0, baseAircraftTransform, 0, rotation, 0);

        modelViewer.getEngine().getTransformManager().setTransform(rootTransformInstance, result);
    }

    private void updateCamera() {
        if (modelViewer == null) return;
        if (wideCamera) {
            modelViewer.getCamera().lookAt(0.0, 1.8, 3.3, 0.0, 0.0, -4.0, 0.0, 1.0, 0.0);
        } else {
            modelViewer.getCamera().lookAt(0.0, 0.75, 0.35, 0.0, 0.0, -4.0, 0.0, 1.0, 0.0);
        }
    }

    private void updateHud() {
        if (hud == null) return;
        hud.setTelemetry(
                flightModel.getSpeedKmh(),
                flightModel.getAltitudeMeters(),
                flightModel.getVerticalSpeed(),
                flightModel.getHeadingDegrees(),
                flightModel.getPitchDegrees(),
                flightModel.getRollDegrees(),
                flightModel.getThrottle(),
                flightModel.isLandingGearDown(),
                wideCamera
        );
    }

    @Override
    public void onControlsChanged(float roll, float pitch, float throttle) {
        flightModel.setControls(roll, pitch, throttle);
    }

    @Override
    public void onGearPressed() {
        flightModel.toggleLandingGear();
        updateHud();
    }

    @Override
    public void onCameraPressed() {
        wideCamera = !wideCamera;
        updateCamera();
        updateHud();
    }

    @Override
    public void onResetPressed() {
        flightModel.reset();
        if (modelViewer != null && modelViewer.getAsset() != null && modelConfigured) {
            modelViewer.resetToDefaultState();
            TransformManager manager = modelViewer.getEngine().getTransformManager();
            manager.getTransform(rootTransformInstance, baseAircraftTransform);
            updateCamera();
        }
        updateHud();
    }
}
