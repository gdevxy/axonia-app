package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.departure.application.DepartureTestSupport;

/** Companies people opened themselves, beside the provisioned ones, on the real modules as {@code axonia_app}. */
abstract class CompanyTestSupport extends DepartureTestSupport {

    @Autowired
    protected CompanyService companies;

    @Autowired
    protected CompanyInvites invites;

    @Autowired
    protected InviteService inviteService;

    @Autowired
    protected InviteAcceptance acceptance;

    /** Opened by Olivia, who has been inside since and stands in it. */
    protected String openedCompany() throws SQLException {

        signInTo(null, OLIVIA);
        var id = companies.open(new OpenCompanyRequest("Northwind", "Platform Guild")).id();
        profile(id, OLIVIA);
        signInTo(id, OLIVIA);
        return id;
    }

    protected static void community(String organizationId, String slug, String name, String status)
            throws SQLException {

        asOwner(("INSERT INTO communities (organization_id, slug, name, kind_id, description, status, created_at, "
                + "updated_at, version) SELECT '%1$s', '%2$s', '%3$s', id, '', '%4$s', now(), now(), 0 "
                + "FROM community_kind WHERE organization_id = '%1$s' ORDER BY id LIMIT 1")
                .formatted(organizationId, slug, name, status));
    }

    protected static void connection(String organizationId, String status) throws SQLException {

        asOwner(("INSERT INTO sso_connection (organization_id, protocol, display_name, status, email_domains, health, "
                + "provider, keycloak_idp_alias, created_at, updated_at, version) VALUES ('%s', 'OIDC', "
                + "'Northwind login', '%s', '', 'UNKNOWN', 'GENERIC_OIDC', 'northwind-%s', now(), now(), 0)")
                .formatted(organizationId, status, UUID.randomUUID()));
    }

    protected static long liveLinks(String organizationId) throws SQLException {
        return countAsOwner("SELECT count(*) FROM community_invite WHERE revoked_at IS NULL AND organization_id = '"
                + organizationId + "'");
    }

    protected static long isMemberOf(String organizationId, String slug, String subject) throws SQLException {
        return countAsOwner(("SELECT count(*) FROM memberships m JOIN communities c ON c.id = m.community_id "
                + "WHERE c.organization_id = '%s' AND c.slug = '%s' AND m.user_id = '%s'")
                .formatted(organizationId, slug, subject));
    }

    /** Runs both once each has a thread, and answers what they returned. */
    protected static <T> List<T> atOnce(Callable<T> first, Callable<T> second) throws Exception {

        var start = new CyclicBarrier(2);
        var results = new ArrayList<T>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var running = List.of(first, second).stream().map(call -> pool.submit(() -> {
                start.await(20, TimeUnit.SECONDS);
                try {
                    return call.call();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            })).toList();
            for (var result : running) {
                results.add(result.get(40, TimeUnit.SECONDS));
            }
        }
        return results;
    }
}
