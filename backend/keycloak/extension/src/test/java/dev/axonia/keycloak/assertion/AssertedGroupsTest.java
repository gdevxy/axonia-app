package dev.axonia.keycloak.assertion;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.UserModel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssertedGroupsTest {

    private final KeycloakSession session = mock(KeycloakSession.class);
    private final UserModel user = mock(UserModel.class);

    @BeforeEach
    void theRealmHoldsThreeProviders() {
        Arrivals.realmHolds(session, List.of(Arrivals.provider("northwind--eu", Arrivals.CONNECTION),
                Arrivals.provider("other", "other-connection"), Arrivals.provider("unmarked", null)));
    }

    /** Keycloak carries the arrival through its login flow by class name and casts back to it. */
    @Test
    void theTaggedGroupsAreAPlainArrayList() {

        var context = asserting(Arrivals.connection(), "a");

        AssertedGroups.tag(context);

        assertThat(context.getContextData().get("user.attributes.groups")).isExactlyInstanceOf(ArrayList.class);
    }

    @Test
    void theGroupsOfTheSameConnectionAreReplacedAndThoseOfProvidersThatExistKept() {

        held("northwind:old", "northwind--eu:older", "other:theirs", "unmarked:theirs", "gone:theirs", "untagged",
                ":nobody");

        AssertedGroups.store(session, user, asserting(Arrivals.connection(), "northwind:new"));

        verify(user).setAttribute("groups", List.of("other:theirs", "unmarked:theirs", "northwind:new"));
    }

    @Test
    void aProviderNamingNoConnectionSpeaksForItselfAlone() {

        held("northwind:old", "northwind--eu:theirs", "unmarked:theirs");

        AssertedGroups.store(session, user,
                asserting(Arrivals.provider(Arrivals.ALIAS, null, Arrivals.ORGANIZATION), "northwind:new"));

        verify(user).setAttribute("groups", List.of("northwind--eu:theirs", "unmarked:theirs", "northwind:new"));
    }

    @Test
    void groupsThatDidNotChangeAreNotWrittenAgain() {

        held("other:theirs", "northwind:same");

        AssertedGroups.store(session, user, asserting(Arrivals.connection(), "northwind:same"));

        verify(user, never()).setAttribute(any(), anyList());
    }

    private void held(String... groups) {
        when(user.getAttributeStream("groups")).thenAnswer(call -> Stream.of(groups));
    }

    private static BrokeredIdentityContext asserting(IdentityProviderModel provider, String... groups) {

        var context = Arrivals.through(provider, null);
        context.setUserAttribute("groups", List.of(groups));
        return context;
    }
}
