package dev.axonia.broker.adapter.out.keycloak;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.shared.api.error.ConflictException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Unit test for {@link KeycloakHubOrganizationsAdapter}.
 *
 * <p>
 * Uses {@link MockRestServiceServer} bound to a {@link RestClient.Builder} so that all HTTP expectations are verified
 * against the adapter's outbound calls without a live Keycloak. Mirrors the harness used by
 * {@code KeycloakIdentityBrokerAdapterTest}.
 *
 * <p>
 * Every HTTP call the adapter makes under each path is registered as an expectation - an unexpected call would fail the
 * mock. Live Keycloak verification is a later integration test.
 */
class KeycloakHubOrganizationsAdapterTest {

    private static final String BASE_URL = "http://kc";
    private static final String REALM = "axonia";
    private static final String TOKEN_ENDPOINT = BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/token";
    private static final String ORG_SEARCH_URL = BASE_URL + "/admin/realms/" + REALM
            + "/organizations?q=alias:rust-hub";
    private static final String ORG_CREATE_URL = BASE_URL + "/admin/realms/" + REALM + "/organizations";
    private static final String MEMBERS_URL = BASE_URL + "/admin/realms/" + REALM + "/organizations/kc-1/members";
    private static final String ORG_DELETE_URL = BASE_URL + "/admin/realms/" + REALM + "/organizations/kc-1";
    private static final String TOKEN_JSON = "{\"access_token\":\"tok\",\"token_type\":\"Bearer\",\"expires_in\":300}";

    private KeycloakGroupsProperties props() {
        return new KeycloakGroupsProperties(BASE_URL, REALM, "svc", "secret");
    }

    private KeycloakHubOrganizationsAdapter adapterOn(RestClient.Builder builder) {
        return new KeycloakHubOrganizationsAdapter(KeycloakAdminClients.on(builder, props()), props());
    }

    // -------------------------------------------------------------------------
    // ensureHubOrganization - alias match on existing org → no POST
    // -------------------------------------------------------------------------

    @Test
    void ensureHubOrganization_returnsExistingIdOnAliasMatch() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"kc-1\",\"name\":\"Rust Hub\",\"alias\":\"rust-hub\"}]", MediaType.APPLICATION_JSON));

        // when
        var id = adapter.ensureHubOrganization("rust-hub", "Rust Hub");

        // then
        assertEquals("kc-1", id);
        server.verify();
    }

    // -------------------------------------------------------------------------
    // ensureHubOrganization - a name match on an unrelated org's alias must NOT be reused (cross-tenant regression)
    // -------------------------------------------------------------------------

    @Test
    void ensureHubOrganization_nameMatchOnUnrelatedAlias_isNotReused_createsInstead() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        // A KC org whose NAME happens to equal the hub slug, but whose ALIAS belongs to an unrelated (e.g.
        // enterprise) tenant - must not be treated as a match.
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(
                withSuccess("[{\"id\":\"kc-enterprise\",\"name\":\"rust-hub\",\"alias\":\"acme-enterprise\"}]",
                        MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.name").value("organization:rust-hub"))
                .andExpect(jsonPath("$.description").value("Rust Hub")).andExpect(jsonPath("$.alias").value("rust-hub"))
                .andRespond(withStatus(HttpStatus.CREATED).header("Location",
                        BASE_URL + "/admin/realms/" + REALM + "/organizations/kc-2"));

        // when
        var id = adapter.ensureHubOrganization("rust-hub", "Rust Hub");

        // then - a fresh org was created rather than reusing the unrelated enterprise org
        assertEquals("kc-2", id);
        server.verify();
    }

    // -------------------------------------------------------------------------
    // ensureHubOrganization - absent → POST create, parse Location header
    // -------------------------------------------------------------------------

    @Test
    void ensureHubOrganization_createsWhenAbsent() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.name").value("organization:rust-hub"))
                .andExpect(jsonPath("$.description").value("Rust Hub")).andExpect(jsonPath("$.alias").value("rust-hub"))
                .andExpect(jsonPath("$.domains[0].name").value("rust-hub.hub.invalid"))
                .andRespond(withStatus(HttpStatus.CREATED).header("Location",
                        BASE_URL + "/admin/realms/" + REALM + "/organizations/kc-2"));

        // when
        var id = adapter.ensureHubOrganization("rust-hub", "Rust Hub");

        // then
        assertEquals("kc-2", id);
        server.verify();
    }

    // -------------------------------------------------------------------------
    // addMember - raw user-id JSON body
    // -------------------------------------------------------------------------

    @Test
    void addMember_postsRawUserId() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(MEMBERS_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON)).andExpect(content().string("\"sub-123\""))
                .andRespond(withStatus(HttpStatus.CREATED));

        // when
        assertDoesNotThrow(() -> adapter.addMember("kc-1", "sub-123"));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // addMember - 409 already-member is tolerated
    // -------------------------------------------------------------------------

    @Test
    void addMember_toleratesAlreadyMemberConflict() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(MEMBERS_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        // then
        assertDoesNotThrow(() -> adapter.addMember("kc-1", "sub-123"));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // ensureHubOrganization - a bodyless search response is treated as absent → create
    // -------------------------------------------------------------------------

    @Test
    void ensureHubOrganization_nullSearchBody_treatedAsAbsent_createsOrganization() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess());

        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED).header("Location",
                        BASE_URL + "/admin/realms/" + REALM + "/organizations/kc-9"));

        // when
        var id = adapter.ensureHubOrganization("rust-hub", "Rust Hub");

        // then
        assertEquals("kc-9", id);
        server.verify();
    }

    // -------------------------------------------------------------------------
    // renameHubOrganization - alias match → PUT with the name built from the id and the new name beside it
    // -------------------------------------------------------------------------

    @Test
    void renameHubOrganization_putsTheNewNameAsTheDescription() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"kc-1\",\"name\":\"Rust Hub\",\"alias\":\"rust-hub\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_CREATE_URL + "/kc-1")).andExpect(method(HttpMethod.GET)).andRespond(withSuccess("""
                {"id":"kc-1","name":"Rust Hub","alias":"rust-hub","attributes":{"tier":["gold"]}}""",
                MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_CREATE_URL + "/kc-1")).andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.attributes.tier[0]").value("gold"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.name").value("organization:rust-hub"))
                .andExpect(jsonPath("$.description").value("Rustaceans"))
                .andExpect(jsonPath("$.alias").value("rust-hub")).andRespond(withStatus(HttpStatus.NO_CONTENT));

        // when
        assertDoesNotThrow(() -> adapter.renameHubOrganization("rust-hub", "Rustaceans"));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // renameHubOrganization - absent alias is a broken invariant, never a create
    // -------------------------------------------------------------------------

    @Test
    void renameHubOrganization_throwsWhenAliasAbsent() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // then
        assertThrows(IllegalStateException.class, () -> adapter.renameHubOrganization("rust-hub", "Rustaceans"));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // createOrganization - missing Location header → IllegalStateException
    // -------------------------------------------------------------------------

    @Test
    void ensureHubOrganization_throwsWhenLocationHeaderAbsent() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));

        // then
        assertThrows(IllegalStateException.class, () -> adapter.ensureHubOrganization("rust-hub", "Rust Hub"));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // deleteHubOrganization - existing org → DELETE by id
    // -------------------------------------------------------------------------

    @Test
    void deleteHubOrganization_existingOrg_issuesDelete() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"kc-1\",\"name\":\"Rust Hub\",\"alias\":\"rust-hub\"}]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_DELETE_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        // when
        assertDoesNotThrow(() -> adapter.deleteHubOrganization("rust-hub"));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // deleteHubOrganization - absent org → no DELETE issued, still success
    // -------------------------------------------------------------------------

    @Test
    void deleteHubOrganization_absentOrg_noOpSuccess() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // when - no DELETE expectation registered: an unexpected call would fail server.verify()
        assertDoesNotThrow(() -> adapter.deleteHubOrganization("rust-hub"));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // deleteHubOrganization - a DELETE answered 404 is tolerated (already absent server-side)
    // -------------------------------------------------------------------------

    @Test
    void deleteHubOrganization_deleteAnswered404_isTolerated() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"kc-1\",\"name\":\"Rust Hub\",\"alias\":\"rust-hub\"}]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_DELETE_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // when
        assertDoesNotThrow(() -> adapter.deleteHubOrganization("rust-hub"));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // deleteHubOrganization - a DELETE answered 500 propagates as RestClientException
    // -------------------------------------------------------------------------

    @Test
    void deleteHubOrganization_deleteAnswered500_throwsRestClientException() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"kc-1\",\"name\":\"Rust Hub\",\"alias\":\"rust-hub\"}]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_DELETE_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        // then
        assertThrows(RestClientException.class, () -> adapter.deleteHubOrganization("rust-hub"));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // createFreshHubOrganization - stale alias present → delete, then create
    // -------------------------------------------------------------------------

    @Test
    void createFreshHubOrganization_staleAlias_deletesThenCreates() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"kc-1\",\"name\":\"Rust Hub\",\"alias\":\"rust-hub\"}]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_DELETE_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.name").value("organization:rust-hub"))
                .andExpect(jsonPath("$.description").value("Rust Hub")).andExpect(jsonPath("$.alias").value("rust-hub"))
                .andRespond(withStatus(HttpStatus.CREATED).header("Location",
                        BASE_URL + "/admin/realms/" + REALM + "/organizations/kc-2"));

        // when
        var id = adapter.createFreshHubOrganization("rust-hub", "Rust Hub");

        // then - the stale org was deleted before the fresh one was created; old members cannot ride along
        assertEquals("kc-2", id);
        server.verify();
    }

    // -------------------------------------------------------------------------
    // createFreshHubOrganization - free alias → no delete, just create
    // -------------------------------------------------------------------------

    @Test
    void createFreshHubOrganization_freeAlias_justCreates() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.name").value("organization:rust-hub"))
                .andExpect(jsonPath("$.description").value("Rust Hub")).andExpect(jsonPath("$.alias").value("rust-hub"))
                .andRespond(withStatus(HttpStatus.CREATED).header("Location",
                        BASE_URL + "/admin/realms/" + REALM + "/organizations/kc-9"));

        // when - no DELETE expectation registered: an unexpected call would fail server.verify()
        var id = adapter.createFreshHubOrganization("rust-hub", "Rust Hub");

        // then
        assertEquals("kc-9", id);
        server.verify();
    }

    // -------------------------------------------------------------------------
    // removeMember - unmanaged first, because Keycloak deletes the account of a managed member it removes
    // -------------------------------------------------------------------------

    @Test
    void removeMember_turnsTheMembershipUnmanagedAndDeletesIt() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = serverKnowingRustHub(builder);
        expectUnmanaged(server, HttpStatus.NO_CONTENT);
        expectMemberDeleted(server, HttpStatus.NO_CONTENT);
        var adapter = adapterOn(builder);

        // when
        assertDoesNotThrow(() -> adapter.removeMember("rust-hub", "sub-123"));

        // then
        server.verify();
    }

    @Test
    void removeMember_deletesNothingWhenTheMembershipStaysManaged() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = serverKnowingRustHub(builder);
        expectUnmanaged(server, HttpStatus.INTERNAL_SERVER_ERROR);
        var adapter = adapterOn(builder);

        // when / then
        assertThrows(RestClientException.class, () -> adapter.removeMember("rust-hub", "sub-123"));
        server.verify();
    }

    @Test
    void removeMember_absentOrganizationIsSuccess() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        var adapter = adapterOn(builder);

        // when
        assertDoesNotThrow(() -> adapter.removeMember("rust-hub", "sub-123"));

        // then
        server.verify();
    }

    @Test
    void removeMember_somebodyWhoIsNoMemberIsSuccess() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = serverKnowingRustHub(builder);
        expectUnmanaged(server, HttpStatus.NOT_FOUND);
        expectMemberRead(server, HttpStatus.NOT_FOUND);
        var adapter = adapterOn(builder);

        // when
        assertDoesNotThrow(() -> adapter.removeMember("rust-hub", "sub-123"));

        // then
        server.verify();
    }

    /** Deleting would take the whole account of a managed member with it, so nothing is deleted. */
    @Test
    void removeMember_failsLoudlyWhenKeycloakHasNoMembershipTypeRoute() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = serverKnowingRustHub(builder);
        expectUnmanaged(server, HttpStatus.NOT_FOUND);
        expectMemberRead(server, HttpStatus.OK);
        var adapter = adapterOn(builder);

        // when / then
        assertThatThrownBy(() -> adapter.removeMember("rust-hub", "sub-123")).isInstanceOf(RestClientException.class)
                .hasMessageContaining("unmanaged");
        server.verify();
    }

    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"BAD_REQUEST", "NOT_FOUND"})
    void addMember_saysSoWhenTheAccountIsGone(HttpStatus refusal) {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = serverRefusingToAdd(builder, refusal, HttpStatus.NOT_FOUND);
        var adapter = adapterOn(builder);

        // when / then
        assertThatThrownBy(() -> adapter.addMember("kc-1", "sub-123")).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("account_gone");
        server.verify();
    }

    @Test
    void addMember_anyOtherRefusalStaysAFailure() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = serverRefusingToAdd(builder, HttpStatus.BAD_REQUEST, HttpStatus.OK);
        var adapter = adapterOn(builder);

        // when / then
        assertThatThrownBy(() -> adapter.addMember("kc-1", "sub-123"))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
        server.verify();
    }

    @Test
    void removeMember_somebodyGoneMeanwhileIsSuccess() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = serverKnowingRustHub(builder);
        expectUnmanaged(server, HttpStatus.NO_CONTENT);
        expectMemberDeleted(server, HttpStatus.NOT_FOUND);
        var adapter = adapterOn(builder);

        // when
        assertDoesNotThrow(() -> adapter.removeMember("rust-hub", "sub-123"));

        // then
        server.verify();
    }

    @Test
    void removeMember_surfacesUnexpectedFailure() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = serverKnowingRustHub(builder);
        expectUnmanaged(server, HttpStatus.NO_CONTENT);
        expectMemberDeleted(server, HttpStatus.INTERNAL_SERVER_ERROR);
        var adapter = adapterOn(builder);

        // when / then
        assertThrows(RestClientException.class, () -> adapter.removeMember("rust-hub", "sub-123"));
        server.verify();
    }

    private static MockRestServiceServer serverKnowingRustHub(RestClient.Builder builder) {

        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"kc-1\",\"alias\":\"rust-hub\",\"name\":\"Rust Hub\"}]", MediaType.APPLICATION_JSON));
        return server;
    }

    private static void expectUnmanaged(MockRestServiceServer server, HttpStatus answer) {

        server.expect(requestTo(MEMBERS_URL + "/sub-123/membership-type")).andExpect(method(HttpMethod.PUT))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().string("\"UNMANAGED\"")).andRespond(withStatus(answer));
    }

    private static void expectMemberDeleted(MockRestServiceServer server, HttpStatus answer) {

        server.expect(requestTo(MEMBERS_URL + "/sub-123")).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(answer));
    }

    private static MockRestServiceServer serverRefusingToAdd(RestClient.Builder builder, HttpStatus refusal,
            HttpStatus account) {

        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MEMBERS_URL)).andExpect(method(HttpMethod.POST)).andRespond(withStatus(refusal));
        server.expect(requestTo(BASE_URL + "/admin/realms/" + REALM + "/users/sub-123"))
                .andExpect(method(HttpMethod.GET)).andRespond(withStatus(account));
        return server;
    }

    private static void expectMemberRead(MockRestServiceServer server, HttpStatus answer) {

        server.expect(requestTo(MEMBERS_URL + "/sub-123")).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(answer));
    }

    @Test
    void memberSubjects_readsEveryPage() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL))
                .andRespond(withSuccess("[{\"id\":\"kc-1\",\"alias\":\"rust-hub\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_CREATE_URL + "/kc-1/members?first=0&max=100"))
                .andRespond(withSuccess(members(0, 100), MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_CREATE_URL + "/kc-1/members?first=90&max=100"))
                .andRespond(withSuccess(members(90, 11), MediaType.APPLICATION_JSON));

        // when
        var actual = adapter.memberSubjects("rust-hub");

        // then
        assertThat(actual).hasSize(101).doesNotHaveDuplicates().contains("member-0", "member-100");
        server.verify();
    }

    /** Everybody after somebody who leaves between two readings moves up by one. */
    @Test
    void memberSubjects_missesNobodyWhenSomebodyLeavesBetweenTwoPages() {

        // given
        var everybody = IntStream.range(0, 101).boxed().toList();
        var afterOneLeft = IntStream.range(1, 101).boxed().toList();
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL))
                .andRespond(withSuccess("[{\"id\":\"kc-1\",\"alias\":\"rust-hub\"}]", MediaType.APPLICATION_JSON));
        var readings = new AtomicInteger();
        server.expect(ExpectedCount.manyTimes(), requestTo(startsWith(ORG_CREATE_URL + "/kc-1/members?first=")))
                .andRespond(request -> {
                    var list = readings.getAndIncrement() == 0 ? everybody : afterOneLeft;
                    var first = Integer.parseInt(
                            UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams().getFirst("first"));
                    return withSuccess(
                            list.stream().skip(first).limit(100).map(number -> "{\"id\":\"member-" + number + "\"}")
                                    .collect(Collectors.joining(",", "[", "]")),
                            MediaType.APPLICATION_JSON).createResponse(request);
                });

        // when / then
        assertThat(adapter.memberSubjects("rust-hub")).contains("member-100");
    }

    @Test
    void isAccountGone_saysSoOnlyWhenTheAccountIsNotFound() {

        // when / then
        assertThat(accountAnswering(HttpStatus.NOT_FOUND).isAccountGone("sub-123")).isTrue();
        assertThat(accountAnswering(HttpStatus.OK).isAccountGone("sub-123")).isFalse();
        assertThatThrownBy(() -> accountAnswering(HttpStatus.BAD_GATEWAY).isAccountGone("sub-123"))
                .isInstanceOf(RestClientException.class);
    }

    private KeycloakHubOrganizationsAdapter accountAnswering(HttpStatus answer) {

        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/admin/realms/" + REALM + "/users/sub-123"))
                .andExpect(method(HttpMethod.GET)).andRespond(withStatus(answer));
        return adapterOn(builder);
    }

    @Test
    void memberSubjects_failsWhenAPageCannotBeRead() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL))
                .andRespond(withSuccess("[{\"id\":\"kc-1\",\"alias\":\"rust-hub\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_CREATE_URL + "/kc-1/members?first=0&max=100"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        // when / then
        assertThatThrownBy(() -> adapter.memberSubjects("rust-hub")).isInstanceOf(RestClientException.class);
    }

    @Test
    void memberSubjects_isNobodyForAnUnknownOrganization() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // when / then
        assertThat(adapter.memberSubjects("rust-hub")).isEmpty();
    }

    private static String members(int from, int count) {

        return IntStream.range(from, from + count).mapToObj(number -> "{\"id\":\"member-" + number + "\"}")
                .collect(Collectors.joining(",", "[", "]"));
    }
}
