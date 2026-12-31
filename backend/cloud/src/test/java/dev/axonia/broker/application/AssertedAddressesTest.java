package dev.axonia.broker.application;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.MemberIdentityLinks.MemberLink;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class AssertedAddressesTest {

    @Mock
    private OrganizationAliases aliases;

    @Mock
    private MemberIdentityLinks links;

    @InjectMocks
    private AssertedAddresses sut;

    @Test
    void anAddressAnswersOnlyForTheOrganizationWhoseConnectionAssertedIt() {

        // given
        when(aliases.of("northwind")).thenReturn(Set.of("northwind-sso", "northwind-sso--eu"));
        when(links.linksOf("ada")).thenReturn(List.of(new MemberLink("google", "ada@home.example"),
                new MemberLink("tailspin-sso", "ada@tailspin.example"),
                new MemberLink("northwind-sso", "ada@northwind.example"),
                new MemberLink("northwind-sso--eu", "ada@northwind.example")));

        // when / then
        assertThat(sut.of("northwind", "ada")).containsExactly("ada@northwind.example");
    }

    @Test
    void aLinkNamedByNoAddressAnswersNothing() {

        // given
        when(aliases.of("northwind")).thenReturn(Set.of("northwind-sso", "northwind-sso--eu"));
        when(links.linksOf("ada"))
                .thenReturn(List.of(new MemberLink("northwind-sso", "ada"), new MemberLink("northwind-sso--eu", null)));

        // when / then
        assertThat(sut.of("northwind", "ada")).isEmpty();
    }

    @Test
    void anOrganizationWithoutAConnectionDoesNotAskTheIdentityProvider() {

        // given
        when(aliases.of("a-hub")).thenReturn(Set.of());

        // when / then
        assertThat(sut.of("a-hub", "ada")).isEmpty();
        verifyNoInteractions(links);
    }
}
