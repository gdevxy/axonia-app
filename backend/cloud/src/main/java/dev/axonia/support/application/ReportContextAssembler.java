package dev.axonia.support.application;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.access.api.Permission;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.shared.api.security.CurrentToken;
import dev.axonia.support.application.port.out.ReportContextSource;

/**
 * Assembles the facts that travel with a report, all of them server-side.
 */
@Component
class ReportContextAssembler implements ReportContextSource {

    private final ClaimsReader claims;
    private final AuthorizationGate gate;
    private final SupportBuildId buildId;

    ReportContextAssembler(ClaimsReader claims, AuthorizationGate gate, SupportBuildId supportBuildId) {

        this.claims = claims;
        this.gate = gate;
        this.buildId = supportBuildId;
    }

    @Override
    public ReportContext assemble(String page, String browser) {

        var identity = claims.read();
        return ReportContext.builder().organizationId(CurrentToken.organization())
                .reporterSubject(CurrentToken.subject()).reporterName(identity.displayName())
                .reporterEmail(identity.email()).permissions(permissions()).page(page).browser(browser)
                .buildId(buildId.supplier().get()).build();
    }

    private List<String> permissions() {

        return gate.currentPermissions().stream().map(Permission::code).sorted(Comparator.naturalOrder()).toList();
    }
}
