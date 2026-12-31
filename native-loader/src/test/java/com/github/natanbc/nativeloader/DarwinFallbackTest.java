package com.github.natanbc.nativeloader;

import com.github.natanbc.nativeloader.system.DefaultArchitectureTypes;
import com.github.natanbc.nativeloader.system.DefaultOperatingSystemTypes;
import com.github.natanbc.nativeloader.system.SystemType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** The test resources have a darwin (universal) and a darwin-aarch64 library, but no darwin-x86-64 one. */
class DarwinFallbackTest {
    private static String load(DefaultArchitectureTypes arch) throws IOException {
        SystemType system = new SystemType(arch, DefaultOperatingSystemTypes.DARWIN);
        try (InputStream stream = LibraryBinaryLoader.fromResources(DarwinFallbackTest.class).loadLibrary(system, "fallback-test")) {
            assertNotNull(stream, arch.identifier());
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).trim();
        }
    }

    @Test
    void prefersPerArchitectureBuild() throws IOException {
        assertEquals("darwin-aarch64", load(DefaultArchitectureTypes.ARMv8_64));
    }

    @Test
    void fallsBackToUniversalBuild() throws IOException {
        assertEquals("darwin", load(DefaultArchitectureTypes.X86_64));
    }
}
