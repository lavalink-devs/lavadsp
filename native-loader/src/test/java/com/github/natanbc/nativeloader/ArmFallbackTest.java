package com.github.natanbc.nativeloader;

import com.github.natanbc.nativeloader.system.DefaultArchitectureTypes;
import com.github.natanbc.nativeloader.system.DefaultOperatingSystemTypes;
import com.github.natanbc.nativeloader.system.SystemType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ArmFallbackTest {
    private static InputStream load(DefaultArchitectureTypes arch, DefaultOperatingSystemTypes os) throws IOException {
        return LibraryBinaryLoader.fromResources(ArmFallbackTest.class).loadLibrary(new SystemType(arch, os), "fallback-test");
    }

    @Test
    void armhfAndAarch32FallBackToLinuxArm() throws IOException {
        for (DefaultArchitectureTypes arch : new DefaultArchitectureTypes[] { DefaultArchitectureTypes.ARM, DefaultArchitectureTypes.ARM_HF, DefaultArchitectureTypes.ARMv8_32 }) {
            try (InputStream stream = load(arch, DefaultOperatingSystemTypes.LINUX)) {
                assertNotNull(stream, arch.identifier());
            }
        }
    }

    @Test
    void otherSystemsDoNotFallBack() throws IOException {
        assertNull(load(DefaultArchitectureTypes.ARMv8_64, DefaultOperatingSystemTypes.LINUX));
        assertNull(load(DefaultArchitectureTypes.X86_64, DefaultOperatingSystemTypes.LINUX));
        assertNull(load(DefaultArchitectureTypes.ARM_HF, DefaultOperatingSystemTypes.LINUX_MUSL));
    }
}
