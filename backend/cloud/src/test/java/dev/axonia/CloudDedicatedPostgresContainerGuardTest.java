package dev.axonia;

import java.nio.file.Path;

/** {@link DedicatedPostgresContainerGuardTest} over every test cloud compiles. */
class CloudDedicatedPostgresContainerGuardTest extends DedicatedPostgresContainerGuardTest {

    @Override
    protected Path calibrationTarget() {

        return Path.of("dev", "axonia", "broker", "adapter", "out", "persistence", "DuplicateAliasGuardRlsTest.java");
    }
}
