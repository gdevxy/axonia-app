package dev.axonia.broker.configuration;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import dev.axonia.broker.application.EmailDomainReleaseSweep;
import dev.axonia.broker.application.IdentityOrganizationRemovalSweep;
import dev.axonia.broker.application.SsoWatchSweep;
import dev.axonia.broker.application.SuccessionRetentionSweep;
import dev.axonia.shared.api.schedule.ClusteredTask;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Each cluster-wide broker cadence reads its own keys, with its own defaults. {@code eachCadenceReadsItsOwnKeys}
 * catches a copy-pasted key that the default-value tests cannot, because a shared key would still match one default.
 */
class BrokerTasksTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(EmailDomainReleaseSweep.class, () -> mock(EmailDomainReleaseSweep.class))
            .withBean(IdentityOrganizationRemovalSweep.class, () -> mock(IdentityOrganizationRemovalSweep.class))
            .withBean(SsoWatchSweep.class, () -> mock(SsoWatchSweep.class))
            .withBean(SuccessionRetentionSweep.class, () -> mock(SuccessionRetentionSweep.class))
            .withUserConfiguration(BrokerTasks.class);

    @Test
    void theWatchDefaultsToDailyAfterTenMinutes() {

        runner.run(context -> assertThat(schedule(context, "ssoWatchTask"))
                .isEqualTo(new ClusteredTask.Every(Duration.ofHours(24), Duration.ofMinutes(10))));
    }

    @Test
    void retentionDefaultsToDailyAfterFifteenMinutes() {

        runner.run(context -> assertThat(schedule(context, "successionRetentionTask"))
                .isEqualTo(new ClusteredTask.Every(Duration.ofHours(24), Duration.ofMinutes(15))));
    }

    @Test
    void domainsAreSettledEveryFiveMinutesAfterTwo() {

        runner.run(context -> assertThat(schedule(context, "emailDomainReleaseTask"))
                .isEqualTo(new ClusteredTask.Every(Duration.ofMinutes(5), Duration.ofMinutes(2))));
    }

    @Test
    void organizationsAreRemovedEveryFiveMinutesAfterThree() {

        runner.run(context -> assertThat(schedule(context, "identityOrganizationRemovalTask"))
                .isEqualTo(new ClusteredTask.Every(Duration.ofMinutes(5), Duration.ofMinutes(3))));
    }

    @Test
    void eachCadenceReadsItsOwnKeys() {

        runner.withPropertyValues("axonia.identity.email-domain-release.interval=7m",
                "axonia.identity.email-domain-release.initial-delay=3m",
                "axonia.identity.organization-removal.interval=9m",
                "axonia.identity.organization-removal.initial-delay=4m", "axonia.identity.sso-watch.interval=12h",
                "axonia.identity.sso-watch.initial-delay=1m", "axonia.identity.succession-retention.interval=48h",
                "axonia.identity.succession-retention.initial-delay=2m").run(context -> {
                    assertThat(schedule(context, "emailDomainReleaseTask"))
                            .isEqualTo(new ClusteredTask.Every(Duration.ofMinutes(7), Duration.ofMinutes(3)));
                    assertThat(schedule(context, "identityOrganizationRemovalTask"))
                            .isEqualTo(new ClusteredTask.Every(Duration.ofMinutes(9), Duration.ofMinutes(4)));
                    assertThat(schedule(context, "ssoWatchTask"))
                            .isEqualTo(new ClusteredTask.Every(Duration.ofHours(12), Duration.ofMinutes(1)));
                    assertThat(schedule(context, "successionRetentionTask"))
                            .isEqualTo(new ClusteredTask.Every(Duration.ofHours(48), Duration.ofMinutes(2)));
                });
    }

    @Test
    void eachTaskIsNamedAfterItsSweep() {

        runner.run(context -> {
            assertThat(context.getBean("emailDomainReleaseTask", ClusteredTask.class).name())
                    .isEqualTo("email-domain-release");
            assertThat(context.getBean("identityOrganizationRemovalTask", ClusteredTask.class).name())
                    .isEqualTo("identity-organization-removal");
            assertThat(context.getBean("ssoWatchTask", ClusteredTask.class).name()).isEqualTo("sso-watch");
            assertThat(context.getBean("successionRetentionTask", ClusteredTask.class).name())
                    .isEqualTo("succession-retention");
        });
    }

    @Test
    void eachTaskRunsItsOwnTick() {

        runner.run(context -> {
            var watch = context.getBean(SsoWatchSweep.class);
            var retention = context.getBean(SuccessionRetentionSweep.class);

            context.getBean("ssoWatchTask", ClusteredTask.class).run().run();
            verify(watch).tick();
            verifyNoInteractions(retention);

            context.getBean("successionRetentionTask", ClusteredTask.class).run().run();
            verify(retention).tick();

            var release = context.getBean(EmailDomainReleaseSweep.class);
            verifyNoInteractions(release);
            context.getBean("emailDomainReleaseTask", ClusteredTask.class).run().run();
            verify(release).tick();

            var removal = context.getBean(IdentityOrganizationRemovalSweep.class);
            verifyNoInteractions(removal);
            context.getBean("identityOrganizationRemovalTask", ClusteredTask.class).run().run();
            verify(removal).tick();
        });
    }

    private static ClusteredTask.Schedule schedule(AssertableApplicationContext context, String bean) {

        return context.getBean(bean, ClusteredTask.class).schedule();
    }
}
