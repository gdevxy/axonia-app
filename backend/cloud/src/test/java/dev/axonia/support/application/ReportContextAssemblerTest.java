package dev.axonia.support.application;

import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.access.api.Permission;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.IdentityClaims;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportContextAssemblerTest {

    private final ClaimsReader claims = mock(ClaimsReader.class);
    private final AuthorizationGate gate = mock(AuthorizationGate.class);

    private final ReportContextAssembler assembler = new ReportContextAssembler(claims, gate,
            new SupportBuildId(() -> "2026.07.29-8c4859b"));

    @AfterEach
    void clearContext() {

        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String subject) {

        var token = Jwt.withTokenValue("token").header("alg", "none").subject(subject).claim("org", "org_acme").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token, java.util.List.of()));
        when(claims.read()).thenReturn(IdentityClaims.builder().userId(subject).organizationId("org_acme")
                .displayName("Ada Lovelace").email("ada@acme.example").build());
        when(gate.currentPermissions()).thenReturn(Set.of(Permission.MEMBER_READ));
    }

    @Test
    void theFactsAreReadFromTheSessionThatFiles() {

        authenticateAs("sub-1");

        var context = assembler.assemble("/events/482", "Chrome 141 on macOS");

        assertThat(context.reporterSubject()).isEqualTo("sub-1");
        assertThat(context.organizationId()).isEqualTo("org_acme");
        assertThat(context.reporterEmail()).isEqualTo("ada@acme.example");
        assertThat(context.buildId()).isEqualTo("2026.07.29-8c4859b");
        assertThat(context.permissions()).containsExactly(Permission.MEMBER_READ.code());
    }
}
