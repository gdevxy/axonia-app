package dev.axonia.broker.application;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.broker.domain.SsoConnectionRecordMother;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class OrganizationAliasesTest {

    @Mock
    private SsoConnectionStore connections;

    @Mock
    private SsoConnectionDomainStore routes;

    @InjectMocks
    private OrganizationAliases sut;

    @Test
    void namesEachConnectionsBaseAliasAndEachRoutes() {

        // given
        when(connections.findByOrganizationId("northwind"))
                .thenReturn(List.of(SsoConnectionRecordMother.any().keycloakIdpAlias("northwind-sso").build()));
        when(routes.findByOrganizationId("northwind"))
                .thenReturn(List.of(route("northwind-sso"), route("northwind-sso--eu")));

        // when / then
        assertThat(sut.of("northwind")).containsExactlyInAnyOrder("northwind-sso", "northwind-sso--eu");
    }

    private static SsoConnectionDomainRecord route(String alias) {
        return SsoConnectionDomainRecord.builder().keycloakIdpAlias(alias).build();
    }
}
