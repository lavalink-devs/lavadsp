# lavadsp

A bunch of lavaplayer audio filters implemented with native code forked from https://github.com/natanbc/lavadsp with mac m1 natives fixes

## Getting Started

### Installing

Replace `VERSION` with the version you want to use. The latest version can be found in the badge above.

Releases up to 0.7.8 were published as `dev.arbjerg:lavadsp` (and `dev.arbjerg:native-loader`), newer ones as `dev.lavalink.lavadsp:lavadsp` (and `dev.lavalink.lavadsp:native-loader`).

#### Gradle

```kotlin
repositories {
    maven("https://maven.lavalink.dev/releases")
}

dependencies {
    implementation("dev.lavalink.lavadsp:lavadsp:VERSION")
}
```

#### Maven

```xml
<repositories>
    <repository>
        <id>lavalink</id>
        <name>Lavalink</name>
        <url>https://maven.lavalink.dev/releases</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>dev.lavalink.lavadsp</groupId>
        <artifactId>lavadsp</artifactId>
        <version>VERSION</version>
    </dependency>
</dependencies>
```

### Basic Usage

```java
AudioPlayer player = manager.createPlayer();
player.setFilterFactory((track, format, output)->{
    TimescalePcmAudioFilter audioFilter = new TimescalePcmAudioFilter(output, format.channelCount, format.sampleRate);
    audioFilter.setSpeed(1.5); //1.5x normal speed
    return Collections.singletonList(audioFilter);
});
```

### Chaining

Filters may be chained to merge their effects:
```java
AudioPlayer player = manager.createPlayer();
player.setFilterFactory((track, format, output)->{
    TremoloPcmAudioFilter tremolo = new TremoloPcmAudioFilter(output, format.channelCount, format.sampleRate);
    tremolo.setDepth(0.75);
    TimescalePcmAudioFilter timescale = new TimescalePcmAudioFilter(tremolo, format.channelCount, format.sampleRate);
    timescale.setSpeed(1.5);
    return Arrays.asList(timescale, tremolo);
});
```

To dynamically choose which filters to use, you can see [this example](https://github.com/natanbc/andesite/blob/0ee816125c99ca0921a1cb4280f30398ac520a9d/api/src/main/java/andesite/player/filter/FilterChainConfiguration.java#L197-L218)

## Supported platforms

Timescale is the only filter with native code (SoundTouch). It is bundled for:

| Operating System | Architecture | Timescale | AVX2  | Requirements                  |
|------------------|--------------|-----------|-------|-------------------------------|
| linux            | x86-64       | ✅         | ✅     | glibc 2.17+                   |
| linux            | x86          | ✅         | ✅     | glibc 2.17+                   |
| linux            | arm          | ✅         | ❌     | glibc 2.17+, armv7 hard-float |
| linux            | armhf[^1]    | ✅         | ❌     | glibc 2.17+, armv7 hard-float |
| linux            | aarch32[^1]  | ✅         | ❌     | glibc 2.17+, armv7 hard-float |
| linux            | aarch64      | ✅         | ❌     | glibc 2.17+                   |
| linux-musl       | x86-64       | ✅         | ✅     |                               |
| linux-musl       | aarch64      | ✅         | ❌     |                               |
| android          | aarch64      | ✅         | ❌     | Android 7+ (e.g. Termux)      |
| windows          | x86-64       | ✅         | ✅     |                               |
| windows          | x86          | ✅         | ✅     |                               |
| windows          | aarch64      | ✅         | ❌     |                               |
| darwin           | x86-64       | ✅         | ✅     | macOS 10.15+                  |
| darwin           | aarch64      | ✅         | ❌     | macOS 11+                     |

[^1]: armhf & aarch32 JVMs load the arm natives.

AVX2 natives are picked at runtime when the CPU supports it, with [native-loader](native-loader).

## Building

`./gradlew build` builds lavadsp & native-loader (Gradle needs Java 17+, the jars run on Java 11+). Without natives in `src/main/resources/natives`
and `native-loader/src/main/resources/natives`, the jars bundle the natives of the last release.

The natives are built by [CI](.github/workflows/build-natives.yml) with CMake, see [natives/CMakeLists.txt](natives/CMakeLists.txt):

```sh
git submodule update --init
cmake -S natives -B build/natives -DCMAKE_BUILD_TYPE=Release   # add -DCMAKE_TOOLCHAIN_FILE=natives/cmake/toolchain-<target>.cmake to cross compile
cmake --build build/natives --config Release                  # libraries in build/natives/dist
```

The Linux targets are cross compiled with [Zig](https://ziglang.org) 0.13.0, Android with the NDK (`ANDROID_NDK_ROOT`).
