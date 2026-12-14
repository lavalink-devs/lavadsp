package com.github.natanbc.nativeloader;

import com.github.natanbc.nativeloader.system.CPUInfo;
import com.github.natanbc.nativeloader.system.CPUType;
import com.github.natanbc.nativeloader.system.DefaultArchitectureTypes;
import com.github.natanbc.nativeloader.system.DefaultOperatingSystemTypes;
import com.github.natanbc.nativeloader.system.SystemType;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Loads the CPU feature detector on this machine. Without LAVADSP_REQUIRE_NATIVES set, the test is skipped if the
 * library fails to load, so local builds on platforms without natives still pass.
 */
class DetectorNativesTest {
    @Test
    void detectsFeatures() {
        SystemType system = new SystemType(DefaultArchitectureTypes.detect(), DefaultOperatingSystemTypes.detect());
        System.out.println("System: " + system.formatSystemName());
        // the detector is only needed to pick x86 builds, so it is not built for every ARM target
        Assumptions.assumeTrue(system.architectureType().cpuType() == CPUType.X86
                || system.osType() != DefaultOperatingSystemTypes.DARWIN && system.osType() != DefaultOperatingSystemTypes.WINDOWS,
                "no detector for " + system.formatSystemName());

        CPUInfo info;
        try {
            info = NativeLibLoader.loadSystemInfo();
        } catch (Throwable t) {
            String require = System.getenv("LAVADSP_REQUIRE_NATIVES");
            if (require == null || require.isEmpty()) {
                Assumptions.abort("natives not available: " + t);
            }
            throw t;
        }
        System.out.println("CPU: " + info.arch() + " " + info.features());
        assertEquals(system.architectureType().cpuType(), info.arch().cpuType());
        assertFalse(info.features().isEmpty(), "features");
    }
}
