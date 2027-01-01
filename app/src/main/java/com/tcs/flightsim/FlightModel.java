package com.tcs.flightsim;

/**
 * Lightweight arcade flight model for the first playable build.
 * Values are deliberately bounded so touch input remains predictable on mobile.
 */
public final class FlightModel {
    private float throttle;
    private float speedMetersPerSecond;
    private float altitudeMeters;
    private float verticalSpeed;
    private float pitchDegrees;
    private float rollDegrees;
    private float headingDegrees;
    private boolean landingGearDown = true;

    private float rollInput;
    private float pitchInput;

    public void setControls(float roll, float pitch, float throttleValue) {
        rollInput = clamp(roll, -1f, 1f);
        pitchInput = clamp(pitch, -1f, 1f);
        throttle = clamp(throttleValue, 0f, 1f);
    }

    public void update(float deltaSeconds) {
        final float dt = clamp(deltaSeconds, 0f, 0.05f);

        // Jet thrust, aerodynamic drag and a conservative maximum speed.
        float thrustAcceleration = throttle * 24.0f;
        float dragAcceleration = 0.45f + 0.00009f * speedMetersPerSecond * speedMetersPerSecond;
        speedMetersPerSecond = clamp(
                speedMetersPerSecond + (thrustAcceleration - dragAcceleration) * dt,
                0f,
                850f
        );

        // Aileron input commands bank. The aircraft gently self-levels when released.
        float wantedRoll = rollInput * 68f;
        rollDegrees += (wantedRoll - rollDegrees) * Math.min(1f, dt * 3.4f);

        // Elevator input changes pitch attitude; a small damping term prevents endless drift.
        pitchDegrees += pitchInput * 27f * dt;
        pitchDegrees = clamp(pitchDegrees, -28f, 32f);
        pitchDegrees *= Math.max(0f, 1f - 0.015f * dt);

        // Coordinated-turn approximation: banking changes heading.
        float turnScale = Math.min(1.8f, speedMetersPerSecond / 180f);
        headingDegrees += (float) Math.sin(Math.toRadians(rollDegrees)) * 25f * turnScale * dt;
        if (headingDegrees > 360f) headingDegrees -= 360f;
        if (headingDegrees < 0f) headingDegrees += 360f;

        // Simplified lift model with a low-speed sink/stall response.
        float liftSpeed = Math.max(0f, speedMetersPerSecond - 72f);
        verticalSpeed = (float) Math.sin(Math.toRadians(pitchDegrees)) * liftSpeed * 0.58f;
        if (speedMetersPerSecond < 72f) {
            verticalSpeed -= (72f - speedMetersPerSecond) * 0.10f;
        }
        if (landingGearDown && altitudeMeters < 3f) {
            verticalSpeed = Math.min(verticalSpeed, 0f);
        }

        altitudeMeters = Math.max(0f, altitudeMeters + verticalSpeed * dt);
        if (altitudeMeters == 0f && verticalSpeed < 0f) {
            verticalSpeed = 0f;
        }
    }

    public void toggleLandingGear() {
        landingGearDown = !landingGearDown;
    }

    public void reset() {
        throttle = 0f;
        speedMetersPerSecond = 0f;
        altitudeMeters = 0f;
        verticalSpeed = 0f;
        pitchDegrees = 0f;
        rollDegrees = 0f;
        headingDegrees = 0f;
        landingGearDown = true;
        rollInput = 0f;
        pitchInput = 0f;
    }

    public float getThrottle() { return throttle; }
    public float getSpeedKmh() { return speedMetersPerSecond * 3.6f; }
    public float getAltitudeMeters() { return altitudeMeters; }
    public float getVerticalSpeed() { return verticalSpeed; }
    public float getPitchDegrees() { return pitchDegrees; }
    public float getRollDegrees() { return rollDegrees; }
    public float getHeadingDegrees() { return headingDegrees; }
    public boolean isLandingGearDown() { return landingGearDown; }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
