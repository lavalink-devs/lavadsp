package com.github.natanbc.nativeloader;

import com.github.natanbc.nativeloader.system.DefaultArchitectureTypes;
import com.github.natanbc.nativeloader.system.DefaultOperatingSystemTypes;
import com.github.natanbc.nativeloader.system.SystemType;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

@FunctionalInterface
public interface LibraryBinaryLoader {
    @Nullable
    InputStream loadLibrary(@Nonnull SystemType type, @Nonnull String name) throws IOException;
    
    @Nonnull
    static LibraryBinaryLoader fromResources() {
        return fromResources(LibraryBinaryLoader.class, "/natives/");
    }
    
    @Nonnull
    static LibraryBinaryLoader fromResources(@Nonnull String root) {
        return fromResources(LibraryBinaryLoader.class, root);
    }
    
    @Nonnull
    static LibraryBinaryLoader fromResources(@Nonnull Class<?> owner) {
        return fromResources(owner, "/natives/");
    }
    
    @Nonnull
    static LibraryBinaryLoader fromResources(@Nonnull Class<?> owner, @Nonnull String root) {
        return (system, name) -> {
            // macOS natives can be built per architecture (darwin-aarch64), prefer those over the universal binary (darwin)
            if(system.osType() == DefaultOperatingSystemTypes.DARWIN) {
                InputStream stream = owner.getResourceAsStream(root + "darwin-" + system.architectureType().identifier() + "/" + system.formatLibraryName(name));
                if(stream != null) {
                    return stream;
                }
            }

            InputStream stream = owner.getResourceAsStream(root + system.formatSystemName() + "/" + system.formatLibraryName(name));
            // armhf & aarch32 JVMs run armv7 hard-float binaries, which libraries without builds for these folders ship as linux-arm
            if(stream == null && isArmAlias(system)) {
                stream = owner.getResourceAsStream(root + "linux-" + DefaultArchitectureTypes.ARM.identifier() + "/" + system.formatLibraryName(name));
            }
            return stream;
        };
    }
    
    private static boolean isArmAlias(@Nonnull SystemType system) {
        return system.osType() == DefaultOperatingSystemTypes.LINUX
                && (system.architectureType() == DefaultArchitectureTypes.ARM_HF
                || system.architectureType() == DefaultArchitectureTypes.ARMv8_32);
    }
    
    @Nonnull
    static LibraryBinaryLoader fromPath(@Nonnull Path path) {
        return (system, name) -> {
            String resourcePath = system.formatSystemName() + "/" + system.formatLibraryName(name);
            return new FileInputStream(path.resolve(resourcePath).normalize().toFile());
        };
    }
}
