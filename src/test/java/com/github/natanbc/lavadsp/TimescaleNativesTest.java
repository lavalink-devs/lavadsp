package com.github.natanbc.lavadsp;

import com.github.natanbc.lavadsp.natives.TimescaleConverter;
import com.github.natanbc.lavadsp.natives.TimescaleNativeLibLoader;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Loads timescale on this machine and processes audio with it. Without LAVADSP_REQUIRE_NATIVES set, the test is
 * skipped if the library fails to load, so local builds on platforms without natives still pass.
 */
class TimescaleNativesTest {
    static void loadOrSkip(Runnable load) {
        try {
            load.run();
        } catch (Throwable t) {
            if (System.getenv("LAVADSP_REQUIRE_NATIVES") == null || System.getenv("LAVADSP_REQUIRE_NATIVES").isEmpty()) {
                Assumptions.abort("natives not available: " + t);
            }
            throw t;
        }
    }

    @Test
    void processesAudio() {
        loadOrSkip(TimescaleNativeLibLoader::loadTimescaleLibrary);
        System.out.println("SoundTouch " + TimescaleNativeLibLoader.getSoundTouchVersion() + " on "
                + System.getProperty("os.name") + " " + System.getProperty("os.arch"));

        // TimescalePcmAudioFilter uses one mono converter per channel, lengths count samples
        int sampleRate = 48000;
        TimescaleConverter converter = new TimescaleConverter(1, sampleRate);
        try {
            converter.setSpeed(1.5);
            // one second of a 440 Hz sine wave
            float[] input = new float[sampleRate];
            for (int i = 0; i < input.length; i++) {
                input[i] = (float) Math.sin(2 * Math.PI * 440 * i / sampleRate);
            }
            float[] output = new float[input.length * 2];
            int written = converter.process(input, 0, input.length, output, 0, output.length);
            converter.flush();
            int read;
            while ((read = converter.read(output, written, output.length - written)) > 0) {
                written += read;
            }

            // 1.5x speed: about 2/3 of the input comes out
            double ratio = (double) written / input.length;
            assertEquals(1 / 1.5, ratio, 0.05, "output/input ratio");
            boolean nonZero = false;
            for (int i = 0; i < written; i++) {
                assertTrue(Float.isFinite(output[i]), "finite output");
                nonZero |= output[i] != 0;
            }
            assertTrue(nonZero, "output is not silent");
        } finally {
            converter.close();
        }
    }
}
