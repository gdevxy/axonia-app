package dev.axonia.broker.adapter.out.access;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import dev.axonia.access.application.port.out.CallerIdentity;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionRecordMother;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;

/** The gate's own caller, in the Cloud as it is wired, on a token carrying the groups of two companies. */
@SpringBootTest
@ActiveProfiles("DEV")
@Sql(scripts = {"/sql/cloud-cleanup.sql", "/sql/cleanup.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class ConnectionGroupsWiringTest {

    @Autowired
    private CallerIdentity caller;

    @Autowired
    private SsoConnectionStore connections;

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void eachCompanySeesTheGroupsOfItsOwnConnection() {

        // given
        givenAConnection("groups-northwind", "groups-northwind-sso");
        givenAConnection("groups-tailspin", "groups-tailspin-sso");
        var claim = List.of("groups-northwind-sso:owners", "groups-tailspin-sso:staff", "everyone");

        // when
        var inNorthwind = groupsIn("groups-northwind", claim);
        var inTailspin = groupsIn("groups-tailspin", claim);

        // then
        assertThat(inNorthwind).containsExactly("owners");
        assertThat(inTailspin).containsExactly("staff");
    }

    private void givenAConnection(String organizationId, String alias) {
        OrganizationScope.runAs(organizationId, () -> connections.save(SsoConnectionRecordMother.any()
                .organizationId(organizationId).keycloakIdpAlias(alias).emailDomains(List.of()).build()));
    }

    private List<String> groupsIn(String organizationId, List<String> claim) {

        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("token")
                .header("alg", "none").subject("ada").claim("org", organizationId).claim("groups", claim).build()));
        return caller.groups();
    }
}
