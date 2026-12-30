package dev.axonia;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.ClassUtils;

import dev.axonia.communication.api.spi.MailServer;
import dev.axonia.identity.api.spi.IdentityAccounts;
import dev.axonia.identity.api.spi.OrganizationCardLookSource;
import dev.axonia.identity.api.spi.OrganizationIdpResolver;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.SignInObserver;
import dev.axonia.identity.api.spi.SignInProviderResolver;
import dev.axonia.identity.api.spi.SuccessionAddresses;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A Cloud test discovers {@link AxoniaApplication} even with {@link CoreTestApplication} and {@link ClosedPortStandIns}
 * on its classpath, as it will in IntelliJ once the open tests are a dependency of the Cloud build: neither is a bean,
 * and every stood-in port resolves to its closed adapter.
 */
@SpringBootTest
@ActiveProfiles("DEV")
class CloudTestConfigurationTest {

    private static final List<Class<?>> STOOD_IN_PORTS = List.of(SuccessionAddresses.class,
            SignInProviderResolver.class, SignInObserver.class, OrganizationMembershipSource.class,
            OrganizationIdpResolver.class, OrganizationCardLookSource.class, IdentityAccounts.class, MailServer.class);

    @Autowired
    private ApplicationContext context;

    @Test
    void neitherTheCoreApplicationNorTheStandInsAreBeans() {

        // when
        var core = context.getBeanNamesForType(CoreTestApplication.class);
        var standIns = context.getBeanNamesForType(ClosedPortStandIns.class);

        // then
        assertThat(core).isEmpty();
        assertThat(standIns).isEmpty();
        assertThat(context.getBeanNamesForType(AxoniaApplication.class)).hasSize(1);
    }

    @Test
    void everyStoodInPortResolvesToItsClosedAdapter() {

        // when
        var adapters = STOOD_IN_PORTS.stream()
                .map(port -> ClassUtils.getUserClass(context.getBean(port)).getPackageName()).toList();

        // then
        assertThat(adapters).hasSize(8).allMatch(
                pkg -> pkg.matches("dev\\.axonia\\.(hub|ring|retired|support|broker)(\\..*)?"), "a closed package");
    }
}
