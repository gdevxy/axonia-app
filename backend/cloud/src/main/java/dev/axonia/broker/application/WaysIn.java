package dev.axonia.broker.application;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.util.function.SingletonSupplier;

import dev.axonia.broker.api.AccountOwnership;
import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.PasswordCredentials;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SocialLogin;
import dev.axonia.identity.api.MemberActivation;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/**
 * Answers {@link AccountOwnership} from the links and the password an account has in the identity provider. Not
 * transactional: the company's side is read and its connection given back before the identity provider is asked.
 */
@Component
@RequiredArgsConstructor
public class WaysIn implements AccountOwnership {

    private final MemberIdentityLinks links;
    private final PasswordCredentials passwords;
    private final SsoConnectionStore connections;
    private final ConnectionRouting routing;
    private final MemberActivation members;

    @Override
    public Account of(String subject) {

        return new ReadOnce(subject);
    }

    private List<String> aliasesOf(String organizationId) {

        return connections.findByOrganizationId(organizationId).stream().map(routing::everyAliasOf)
                .flatMap(List::stream).toList();
    }

    private final class ReadOnce implements Account {

        private final String subject;
        private final SingletonSupplier<List<String>> linked;
        private final SingletonSupplier<Boolean> password;

        private ReadOnce(String subject) {

            this.subject = subject;
            this.linked = SingletonSupplier.of(() -> links.federatedIdentitiesOf(subject));
            this.password = SingletonSupplier.of(() -> passwords.hasPassword(subject));
        }

        @Override
        public boolean ownedByPerson() {

            return linked.obtain().stream().anyMatch(alias -> SocialLogin.ofAlias(alias).isPresent())
                    || password.obtain();
        }

        @Override
        public boolean vouchedBy(String organizationId) {

            return OrganizationScope.runAs(organizationId, () -> members.isDirectoryManaged(organizationId, subject))
                    || linkedOnOneOf(OrganizationScope.runAs(organizationId, () -> aliasesOf(organizationId)));
        }

        private boolean linkedOnOneOf(List<String> aliases) {

            return !aliases.isEmpty() && linked.obtain().stream().anyMatch(aliases::contains);
        }
    }
}
