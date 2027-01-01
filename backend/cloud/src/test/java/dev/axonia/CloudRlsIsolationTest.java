package dev.axonia;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.*;

import static org.assertj.core.api.Assertions.*;

/**
 * Isolation of the closed tables, and every RLS-enabled table accounted for: probed by an {@link IsolationProbe}
 * anywhere on the test classpath, or awaiting a probe in exactly one half's list.
 */
class CloudRlsIsolationTest {

    // Closed tables awaiting an isolation test; this list may only shrink.
    static final Set<String> NOT_PROBED = Set.of("billing_adjustment", "sso_succession_link", "support_report_receipt");

    // Lower this when a table leaves NOT_PROBED for a probe; never raise it.
    static final int NOT_PROBED_MAX = 3;

    private static final RlsProbeDatabase DB = new RlsProbeDatabase(CloudMigrationChain.CLOUD);

    @BeforeAll
    static void start() {
        DB.start();
    }

    @AfterAll
    static void stop() {
        DB.stop();
    }

    private java.sql.Connection asApp() throws Exception {
        return DB.asApp();
    }

    @Test
    void everyRlsEnabledTableIsProbedOrAwaitingAProbe() throws Exception {

        // given
        var sets = List.of(IsolationProbes.byTable().keySet(), RlsIsolationTest.NOT_PROBED, NOT_PROBED);

        // when
        var live = DB.rlsEnabledTables();

        // then
        assertThat(inMoreThanOne(sets)).as("tables both probed and awaiting a probe, or awaiting one in both halves")
                .isEmpty();
        assertThat(live).as("RLS-enabled tables neither probed nor awaiting a probe: probe each with "
                + "@IsolationProbe, or list it as awaiting one in its half").isSubsetOf(union(sets));
        assertThat(union(sets)).as("tables probed or awaiting a probe that have no RLS: drop them").isSubsetOf(live);
        assertThat(NOT_PROBED).as(RlsIsolationTest.NOT_PROBED_MAX_MISMATCH).hasSize(NOT_PROBED_MAX);
    }

    @Test
    void everyIsolationProbeBesideThisTestRuns() {

        IsolationProbes.assertEveryProbeBesideRuns(getClass());
    }

    private static Set<String> inMoreThanOne(List<Set<String>> sets) {

        var seen = new TreeSet<String>();
        var repeated = new TreeSet<String>();
        sets.stream().flatMap(Set::stream).forEach(table -> {
            if (!seen.add(table)) {
                repeated.add(table);
            }
        });
        return repeated;
    }

    private static Set<String> union(List<Set<String>> sets) {

        return sets.stream().flatMap(Set::stream).collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    @IsolationProbe("sso_connection")
    void ssoConnectionIsTenantIsolated() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given
            s.execute("SET app.current_org = 'default'");
            s.execute("INSERT INTO sso_connection (organization_id, protocol, display_name, status, email_domains,"
                    + " health, provider, keycloak_idp_alias, created_at, updated_at, version)"
                    + " VALUES ('default','OIDC','Acme','DRAFT','acme.example','UNKNOWN','GENERIC_OIDC','acme-okta-t',"
                    + " now(), now(), 0)");
            s.execute("SET app.current_org = 'acme'");

            // when
            try (var rs = s
                    .executeQuery("SELECT count(*) FROM sso_connection WHERE keycloak_idp_alias='acme-okta-t'")) {
                rs.next();

                // then
                assertThat(rs.getInt(1)).isZero(); // acme cannot see default's connection
            }
        }
    }

    @Test
    @IsolationProbe("sso_email_domain_claim")
    void ssoEmailDomainClaimIsTenantIsolated() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given - a domain 'default' has proved it owns
            s.execute("SET app.current_org = 'default'");
            s.execute("INSERT INTO sso_email_domain_claim (organization_id, domain, token, verified_at, created_at,"
                    + " updated_at, version)"
                    + " VALUES ('default','isolation.example','tok-t6', now(), now(), now(), 0)");
            s.execute("SET app.current_org = 'acme'");

            // when - acme tries to take the proved claim over, not merely to read it
            int stolen = s.executeUpdate(
                    "UPDATE sso_email_domain_claim SET organization_id='acme' WHERE domain='isolation.example'");

            // then
            assertThat(stolen).isZero(); // acme cannot see, and so cannot take, default's claim
        }
    }

    @Test
    @IsolationProbe("email_domain_settlement")
    void emailDomainSettlementIsTenantIsolated() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given
            s.execute("SET app.current_org = 'default'");
            s.execute("INSERT INTO email_domain_settlement (organization_id, domain, due_at)"
                    + " VALUES ('default','isolation.example', now())");
            s.execute("SET app.current_org = 'acme'");

            // when
            int taken = s.executeUpdate("DELETE FROM email_domain_settlement WHERE domain='isolation.example'");

            // then
            assertThat(taken).isZero();
        }
    }

    @Test
    @IsolationProbe("company_space")
    void aCompanySpaceIsTenantIsolated() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given
            s.execute("SET app.current_org = 'rls-company'");
            s.execute("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                    + " VALUES ('rls-company','Northwind','ENTERPRISE', now(), now())");
            s.execute("INSERT INTO company_space (organization_id, opened_by_person, invite_links, created_at,"
                    + " updated_at) VALUES ('rls-company', true, false, now(), now())");
            s.execute("SET app.current_org = 'acme'");

            // when
            int switched = s
                    .executeUpdate("UPDATE company_space SET invite_links = true WHERE organization_id='rls-company'");

            // then
            assertThat(switched).isZero();
            try (var rs = s.executeQuery("SELECT count(*) FROM company_space WHERE organization_id='rls-company'")) {
                rs.next();
                assertThat(rs.getInt(1)).isZero();
            }
            assertThatThrownBy(() -> s.execute("INSERT INTO company_space (organization_id, opened_by_person,"
                    + " invite_links, created_at, updated_at) VALUES ('rls-company', true, true, now(), now())"))
                    .hasMessageContaining("row-level security");
        }
    }

    @Test
    @IsolationProbe("identity_organization_removal")
    void anIdentityOrganizationRemovalIsTenantIsolated() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given
            s.execute("SET app.current_org = 'rls-removal'");
            s.execute("INSERT INTO identity_organization_removal (organization_id, due_at)"
                    + " VALUES ('rls-removal', now())");
            s.execute("SET app.current_org = 'acme'");

            // when
            int taken = s
                    .executeUpdate("DELETE FROM identity_organization_removal WHERE organization_id = 'rls-removal'");

            // then
            assertThat(taken).isZero();
            assertThatThrownBy(() -> s.execute("INSERT INTO identity_organization_removal (organization_id, due_at)"
                    + " VALUES ('rls-other', now())")).hasMessageContaining("row-level security");
        }
    }

    @Test
    void whoOwnsWhatIsNotReadableByTheApplicationRole() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            assertThatThrownBy(() -> s.executeQuery("SELECT subject FROM owned_space"))
                    .hasMessageContaining("permission denied");
        }
    }

    @Test
    void publicHubIsVisibleWithNoTenantSet() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given - a public hub and a private hub, each with its card, inserted under their own org scope
            s.execute("SET app.current_org = 'rls-pub-hub'");
            s.execute("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                    + " VALUES ('rls-pub-hub','Public Hub','HUB', now(), now())");
            s.execute(
                    "INSERT INTO hub_card (organization_id, visibility, tagline, member_count, created_at, updated_at)"
                            + " VALUES ('rls-pub-hub','PUBLIC','hello',1, now(), now())");
            s.execute("SET app.current_org = 'rls-priv-hub'");
            s.execute("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                    + " VALUES ('rls-priv-hub','Private Hub','HUB', now(), now())");
            s.execute("INSERT INTO hub_card (organization_id, visibility, member_count, created_at, updated_at)"
                    + " VALUES ('rls-priv-hub','PRIVATE',1, now(), now())");
            s.execute("RESET app.current_org");

            // when - an anonymous connection (no app.current_org) reads the registry and the cards
            try (var rs = s.executeQuery("SELECT o.id FROM organization o JOIN hub_card c ON c.organization_id = o.id"
                    + " WHERE o.id IN ('rls-pub-hub','rls-priv-hub')")) {

                // then - only the PUBLIC hub is visible, row and card alike (the single sanctioned cross-tenant read)
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualTo("rls-pub-hub");
                assertThat(rs.next()).isFalse();
            }
            try (var rs = s.executeQuery("SELECT count(*) FROM organization WHERE id = 'rls-priv-hub'")) {
                rs.next();
                assertThat(rs.getInt(1)).isZero();
            }
        }
    }

    @Test
    @IsolationProbe("hub_card")
    void aHubCardIsIsolatedByOrganizationUnlessItIsPublic() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given - a private hub's card, inserted under its own scope
            s.execute("SET app.current_org = 'rls-card-hub'");
            s.execute("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                    + " VALUES ('rls-card-hub','Card Hub','HUB', now(), now())");
            s.execute("INSERT INTO hub_card (organization_id, visibility, member_count, created_at, updated_at)"
                    + " VALUES ('rls-card-hub','PRIVATE',1, now(), now())");

            // when - another Organization looks at it
            s.execute("SET app.current_org = 'acme'");

            // then - it can neither read, bump, nor delete the card, nor mint one for the hub
            try (var rs = s.executeQuery("SELECT count(*) FROM hub_card WHERE organization_id = 'rls-card-hub'")) {
                rs.next();
                assertThat(rs.getInt(1)).isZero();
            }
            assertThat(s.executeUpdate(
                    "UPDATE hub_card SET member_count = member_count + 1 WHERE organization_id = 'rls-card-hub'"))
                    .isZero();
            assertThat(s.executeUpdate("DELETE FROM hub_card WHERE organization_id = 'rls-card-hub'")).isZero();
            assertThatThrownBy(() -> s
                    .execute("INSERT INTO hub_card (organization_id, visibility, member_count, created_at, updated_at)"
                            + " VALUES ('rls-probe','PUBLIC',1, now(), now())"))
                    .hasMessageContaining("row-level security");

            // and a public card is readable, never writable, from another scope
            s.execute("SET app.current_org = 'rls-card-hub'");
            s.execute("UPDATE hub_card SET visibility = 'PUBLIC' WHERE organization_id = 'rls-card-hub'");
            s.execute("SET app.current_org = 'acme'");
            try (var rs = s.executeQuery("SELECT count(*) FROM hub_card WHERE organization_id = 'rls-card-hub'")) {
                rs.next();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }
            assertThat(s.executeUpdate("UPDATE hub_card SET tagline = 'hacked' WHERE organization_id = 'rls-card-hub'"))
                    .isZero();
        }
    }

    /**
     * The whole safety argument for {@code sso_connection_test_ticket_auth_lookup} being {@code USING (true)} is that
     * the read has to happen with no Organization in scope - a sign-in test runs in a browser holding no axonia session
     * at all - and that the opaque secret behind {@code token_hash} is what authorises it. Both halves are asserted
     * here rather than reasoned about: the row answers a hash lookup with no scope set, and no scope, or the wrong one,
     * can spend it.
     */
    @Test
    @IsolationProbe("sso_connection_test_ticket")
    void connectionTestTicketAuthLookupIsReadableWithoutScopeButNeverWritable() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given - a ticket minted under its own Organization's scope
            s.execute("SET app.current_org = 'default'");
            var connectionId = insertSsoConnection(s, "default", "rls-ticket-lookup");
            s.execute("INSERT INTO sso_connection_test_ticket (organization_id, sso_connection_id, keycloak_idp_alias,"
                    + " token_hash, expires_at, created_at, updated_at, version)" + " VALUES ('default'," + connectionId
                    + ",'rls-ticket-lookup','hash-ticket-1', now(), now(), now(), 0)");

            // when / then - the redeem lookup sees it with no org at all
            s.execute("RESET app.current_org");
            try (var rs = s.executeQuery(
                    "SELECT count(*) FROM sso_connection_test_ticket WHERE token_hash = 'hash-ticket-1'")) {
                rs.next();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }

            // then - but no scope, and the wrong scope, cannot spend it
            assertThat(s.executeUpdate("UPDATE sso_connection_test_ticket SET redeemed_at = now()"
                    + " WHERE token_hash = 'hash-ticket-1'")).isZero();
            s.execute("SET app.current_org = 'acme'");
            assertThat(s.executeUpdate("UPDATE sso_connection_test_ticket SET redeemed_at = now()"
                    + " WHERE token_hash = 'hash-ticket-1'")).isZero();
            assertThat(s.executeUpdate("DELETE FROM sso_connection_test_ticket WHERE token_hash = 'hash-ticket-1'"))
                    .isZero();
        }
    }

    /**
     * Minting is the org-scoped half. A foreign key is checked with row-level security bypassed, so naming another
     * Organization's connection gets past the constraint and has to be refused by the write policy.
     */
    @Test
    @IsolationProbe("sso_connection_test_ticket")
    void connectionTestTicketWriteIsOrganizationIsolated() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given - a connection belonging to 'default'
            s.execute("SET app.current_org = 'default'");
            var connectionId = insertSsoConnection(s, "default", "rls-ticket-isolated");

            // when the caller is scoped elsewhere
            s.execute("SET app.current_org = 'acme'");

            // then it cannot mint a ticket authorising a verdict inside another Organization (WITH CHECK denies it)
            assertThatThrownBy(
                    () -> s.execute("INSERT INTO sso_connection_test_ticket (organization_id, sso_connection_id,"
                            + " keycloak_idp_alias, token_hash, expires_at, created_at, updated_at, version)"
                            + " VALUES ('default'," + connectionId
                            + ",'rls-ticket-isolated','hash-ticket-sneaky', now(), now(), now(), 0)"))
                    .hasMessageContaining("row-level security");
        }
    }

    /**
     * The verdict write at the far end of the same walk, which no other test in the suite can see. A sign-in test's
     * result is recorded by an unauthenticated caller, so it runs inside {@code OrganizationScope.runAs} rather than
     * under a request's own scope - and {@code ConnectionTestVerdictTest} exercises it on {@code jdbc:tc}, which
     * connects as the table OWNER and bypasses {@code sso_connection}'s isolation policy by ownership. That test can
     * prove the SQL and the scope wrapping are present; only this one, as {@code axonia_app}, can prove Postgres
     * accepts the row in the right scope and refuses it in every other.
     *
     * <p>
     * The UPDATE below is {@code SsoConnectionRepository#stampTestResult}'s statement, columns and all: the point is
     * that the real write is accepted, not that some simpler write would be.
     */
    @Test
    @IsolationProbe("sso_connection")
    void connectionTestVerdictWriteIsOrganizationIsolated() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given - a connection belonging to 'default'
            s.execute("SET app.current_org = 'default'");
            var connectionId = insertSsoConnection(s, "default", "rls-verdict");

            // when the verdict is recorded in that connection's own Organization, it lands
            assertThat(s.executeUpdate(stampTestResult(connectionId))).isEqualTo(1);

            // then - with no scope at all it matches nothing, and neither does another Organization's
            s.execute("RESET app.current_org");
            assertThat(s.executeUpdate(stampTestResult(connectionId))).isZero();
            s.execute("SET app.current_org = 'acme'");
            assertThat(s.executeUpdate(stampTestResult(connectionId))).isZero();
        }
    }

    /** {@code SsoConnectionRepository#stampTestResult}'s statement, with its parameters filled in. */
    private String stampTestResult(long connectionId) {
        return "UPDATE sso_connection SET last_test_outcome = 'PASSED', last_test_detail = NULL,"
                + " last_test_at = now() WHERE id = " + connectionId + " AND organization_id = 'default'";
    }

    /**
     * The per-route sibling of {@code connectionTestVerdictWriteIsOrganizationIsolated}, exercising
     * {@code SsoConnectionDomainRepository#stampRouteTestResult}'s own UPDATE rather than
     * {@code SsoConnectionRepository#stampTestResult}'s: {@code sso_connection_domain} carries its own
     * {@code organization_isolation} policy (V86), and {@code SsoConnectionDomainRepositoryTest} runs on
     * {@code jdbc:tc}, which connects as the table OWNER and bypasses it by ownership. That test can prove the SQL and
     * the parameter binding are correct; only this one, as {@code axonia_app}, can prove Postgres accepts the row in
     * the right scope and refuses it in every other.
     *
     * <p>
     * The UPDATE below is {@code SsoConnectionDomainRepository#stampRouteTestResult}'s statement, columns and all: the
     * point is that the real write is accepted, not that some simpler write would be.
     */
    @Test
    @IsolationProbe("sso_connection_domain")
    void routeTestVerdictWriteIsOrganizationIsolated() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given - a connection and one of its route rows, both belonging to 'default'
            s.execute("SET app.current_org = 'default'");
            var connectionId = insertSsoConnection(s, "default", "rls-route-verdict");
            insertSsoConnectionDomain(s, "default", connectionId, "route-verdict.example", "rls-route-verdict-alias");

            // when the verdict is recorded in that route's own Organization, it lands
            assertThat(s.executeUpdate(stampRouteTestResult("rls-route-verdict-alias"))).isEqualTo(1);

            // then - with no scope at all it matches nothing, and neither does another Organization's
            s.execute("RESET app.current_org");
            assertThat(s.executeUpdate(stampRouteTestResult("rls-route-verdict-alias"))).isZero();
            s.execute("SET app.current_org = 'acme'");
            assertThat(s.executeUpdate(stampRouteTestResult("rls-route-verdict-alias"))).isZero();
        }
    }

    /** {@code SsoConnectionDomainRepository#stampRouteTestResult}'s statement, with its parameters filled in. */
    private String stampRouteTestResult(String alias) {
        return "UPDATE sso_connection_domain SET last_test_outcome = 'PASSED', last_test_detail = NULL,"
                + " last_test_at = now() WHERE organization_id = 'default' AND keycloak_idp_alias = '" + alias + "'";
    }

    /** The parent row a ticket has to hang off, inserted under whatever scope the caller has already set. */
    private long insertSsoConnection(java.sql.Statement s, String organizationId, String alias) throws Exception {
        try (var rs = s.executeQuery("INSERT INTO sso_connection (organization_id, protocol, display_name, status,"
                + " email_domains, health, provider, keycloak_idp_alias, created_at, updated_at, version)"
                + " VALUES ('" + organizationId + "','OIDC','RLS Ticket Probe','DRAFT','','UNKNOWN','GENERIC_OIDC','"
                + alias + "', now(), now(), 0) RETURNING id")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    /** A route row hanging off a connection, inserted under whatever scope the caller has already set. */
    private void insertSsoConnectionDomain(java.sql.Statement s, String organizationId, long connectionId,
            String domain, String alias) throws Exception {
        s.execute("INSERT INTO sso_connection_domain (sso_connection_id, organization_id, domain,"
                + " keycloak_idp_alias, created_at, updated_at, version) VALUES (" + connectionId + ",'"
                + organizationId + "','" + domain + "','" + alias + "', now(), now(), 0)");
    }

    @Test
    @IsolationProbe("community_invite")
    void inviteAuthLookupIsReadableWithoutScopeButNeverWritable() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given: an invite minted under its own hub's scope
            s.execute("SET app.current_org = 'hub-a'");
            s.execute("INSERT INTO community_invite "
                    + "(organization_id, code, created_by, use_count, created_at, updated_at, version) "
                    + "VALUES ('hub-a', 'code-rls-1', 'sub-1', 0, now(), now(), 0)");

            // when / then: the pre-scope accept and preview lookup sees it with no org at all
            s.execute("RESET app.current_org");
            try (var rs = s.executeQuery("SELECT count(*) FROM community_invite WHERE code = 'code-rls-1'")) {
                rs.next();
                assertThat(rs.getInt(1)).isEqualTo(1);
            }

            // then: yet neither no scope nor the wrong scope can touch it
            assertThat(s.executeUpdate("UPDATE community_invite SET use_count = 9 WHERE code = 'code-rls-1'")).isZero();
            s.execute("SET app.current_org = 'hub-b'");
            assertThat(s.executeUpdate("UPDATE community_invite SET use_count = 9 WHERE code = 'code-rls-1'")).isZero();
            assertThat(s.executeUpdate("DELETE FROM community_invite WHERE code = 'code-rls-1'")).isZero();
        }
    }

    /**
     * A Hub regression: V16's public-hub directory policy on {@code communities}, dropped by V17, must not come back.
     * Only a closed migration can bring it back, so it is probed here; {@code RlsIsolationTest} probes the table
     * itself.
     */
    @Test
    void publicHubCommunityStaysInvisibleCrossOrg() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given: a public hub with one community and one RLS-protected content row. The public directory
            // (V17) no longer reads communities cross-org, since it only ever exposes the hub's own card facts, so
            // the community_public_hub_directory policy (V16) was dropped and the communities table is once again
            // strictly org-isolated, same as any other content table.
            s.execute("SET app.current_org = 'rls-pub-hub2'");
            s.execute("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                    + " VALUES ('rls-pub-hub2','Hub Two','HUB', now(), now())");
            s.execute("INSERT INTO community_kind (organization_id, label, created_at, updated_at, version)"
                    + " VALUES ('rls-pub-hub2','Guild', now(), now(), 0)");
            s.execute("INSERT INTO communities (organization_id, slug, name, description, status, kind_id,"
                    + " created_at, updated_at, version)"
                    + " SELECT 'rls-pub-hub2','rls-comm','Rls Comm','', 'ACTIVE', k.id, now(), now(), 0"
                    + " FROM community_kind k WHERE k.organization_id = 'rls-pub-hub2' AND k.label = 'Guild'");
            s.execute(
                    "INSERT INTO identity_user (organization_id, user_id, display_name, scim_id, arrival, created_at, updated_at, version)"
                            + " VALUES ('rls-pub-hub2','hub2-user','H2','scim-hub2-user','SYNCED', now(), now(), 0)");
            s.execute("RESET app.current_org");

            // when / then: the community stays invisible anonymously, just like any other org-scoped content,
            try (var rs = s.executeQuery("SELECT count(*) FROM communities WHERE slug = 'rls-comm'")) {
                rs.next();
                assertThat(rs.getInt(1)).isZero();
            }
            // and so does identity_user, which never had a public-hub policy
            try (var rs = s.executeQuery("SELECT count(*) FROM identity_user WHERE user_id = 'hub2-user'")) {
                rs.next();
                assertThat(rs.getInt(1)).isZero();
            }
        }
    }

    @Test
    @IsolationProbe("company_space_notice")
    void aCompanyNoticeIsTenantIsolated() throws Exception {
        try (var c = asApp(); var s = c.createStatement()) {
            // given
            s.execute("SET app.current_org = 'rls-notice'");
            s.execute("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                    + " VALUES ('rls-notice','Northwind','ENTERPRISE', now(), now())");
            s.execute("INSERT INTO company_space_notice (organization_id, subject, community_name, created_at)"
                    + " VALUES ('rls-notice', 'alice', 'Platform Guild', now())");
            s.execute("SET app.current_org = 'acme'");

            // when
            int deleted = s.executeUpdate("DELETE FROM company_space_notice WHERE organization_id='rls-notice'");

            // then
            assertThat(deleted).isZero();
            try (var rs = s
                    .executeQuery("SELECT count(*) FROM company_space_notice WHERE organization_id='rls-notice'")) {
                rs.next();
                assertThat(rs.getInt(1)).isZero();
            }
            assertThatThrownBy(() -> s.execute("INSERT INTO company_space_notice (organization_id, subject,"
                    + " community_name, created_at) VALUES ('rls-notice', 'bob', 'Platform Guild', now())"))
                    .hasMessageContaining("row-level security");
        }
    }
}
