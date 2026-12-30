package dev.axonia;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.BootstrapUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every Spring test cloud compiles runs on {@link AxoniaApplication}: none resolves {@link CoreTestApplication}, and
 * none inherits {@link CoreSpringBootTest} or the stand-ins, whose configuration a Cloud class cannot reset. It
 * resolves the configuration the way Spring does, without starting a context, so a subclass that forgets the reset is
 * named here rather than passing on open beans alone.
 */
class CloudTestsRunTheCloudApplicationTest {

    @Test
    void noCloudTestResolvesTheCoreApplication() {

        // given
        var cloudTests = cloudTests();

        // when
        var onCore = cloudTests.stream()
                .filter(type -> List.of(BootstrapUtils.resolveTestContextBootstrapper(type)
                        .buildMergedContextConfiguration().getClasses()).contains(CoreTestApplication.class))
                .map(Class::getName).sorted().toList();

        // then
        assertThat(cloudTests).as("the scan sees the Cloud tests").isNotEmpty();
        assertThat(onCore)
                .as("Cloud tests resolving CoreTestApplication: reset the inherited configuration with "
                        + "@ContextConfiguration(classes = AxoniaApplication.class, inheritLocations = false)")
                .isEmpty();
    }

    @Test
    void noCloudTestInheritsTheCoreSpringBootTestOrTheStandIns() {

        // when
        var inheriting = cloudTests().stream().filter(CompiledTestClasses::inheritsCoreConfiguration)
                .map(Class::getName).sorted().toList();

        // then
        assertThat(inheriting)
                .as("Cloud tests inheriting @CoreSpringBootTest or ClosedPortStandIns, which no Cloud "
                        + "class can reset: share the behaviour through a fixture class or a Cloud-side base instead")
                .isEmpty();
    }

    private List<Class<?>> cloudTests() {

        return CompiledTestClasses.springTestsBeside(getClass());
    }
}
