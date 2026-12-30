package dev.axonia.broker.adapter.in.event;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.task.TaskExecutor;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pins the guard {@link PlatformAccountBackfill}'s javadoc describes: under the test profile's
 * {@code axonia.identity.platform-account-backfill.enabled=false}, the bean is absent from the context. Present, it
 * would call Keycloak from every cached context as it booted and write accounts beneath whatever that context's tests
 * were asserting.
 */
@SpringBootTest
@ActiveProfiles("DEV")
class PlatformAccountBackfillDisabledInTestsTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void theBackfillBeanIsAbsentUnderTheTestProfilesDisableFlag() {

        assertThat(context.getBeanNamesForType(PlatformAccountBackfill.class)).isEmpty();
    }

    /** What the backfill runs on where it is enabled, named here because the test profile never builds the bean. */
    @Test
    void theExecutorTheBackfillRunsOnExists() {

        assertThat(context.getBean("applicationTaskExecutor")).isInstanceOf(TaskExecutor.class);
    }
}
