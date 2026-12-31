package dev.axonia.identity.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import dev.axonia.CoreSpringBootTest;
import dev.axonia.identity.api.spi.ArrivingAddresses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/** Somebody's first request, where their token does not carry the address the directory pushed them under. */
@CoreSpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("DEV")
class ArrivingAddressesTest {

    private static final String SUBJECT = "sub-iris";
    private static final String ADDRESS = "iris@northwind.test";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private ArrivingAddresses addresses;

    private String organization;

    @BeforeEach
    void anOrganization() {

        organization = "arriving-" + UUID.randomUUID();
        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES (?, 'Northwind', "
                + "'ENTERPRISE', now(), now())", organization);
        when(addresses.of(organization, SUBJECT)).thenReturn(List.of(ADDRESS));
    }

    @AfterEach
    void cleanUp() {

        jdbc.update("DELETE FROM identity_user WHERE organization_id = ?", organization);
        jdbc.update("DELETE FROM organization WHERE id = ?", organization);
    }

    @Test
    void theyTakeTheProfileTheirDirectoryPushedAndItKeepsItsAddress() {

        // given
        pushed(true);

        // when
        assertThat(me(null)).hasStatusOk();
        assertThat(me(null)).hasStatusOk();

        // then
        assertThat(profiles()).singleElement().satisfies(
                profile -> assertThat(profile).containsEntry("user_id", SUBJECT).containsEntry("email", ADDRESS));
        verify(addresses).of(organization, SUBJECT);
    }

    @Test
    void theyTakeItWhereTheTokenCarriesAnotherAddress() {

        // given
        pushed(true);

        // when
        assertThat(me("iris@elsewhere.test")).hasStatusOk();

        // then
        assertThat(profiles()).singleElement()
                .satisfies(profile -> assertThat(profile).containsEntry("user_id", SUBJECT));
    }

    @Test
    void theyAreOutWhereTheDirectorySwitchedThemOff() {

        // given
        pushed(false);

        // when
        assertThat(me(null)).hasStatus(403);
        assertThat(me(null)).hasStatus(403);

        // then
        assertThat(profiles()).singleElement().satisfies(
                profile -> assertThat(profile).containsEntry("user_id", SUBJECT).containsEntry("active", false));
        verify(addresses).of(organization, SUBJECT);
    }

    @Test
    void nobodyIsLetInWhileTheQuestionIsUnanswered() {

        // given
        pushed(true);
        when(addresses.of(organization, SUBJECT)).thenThrow(new IllegalStateException("unavailable"));

        // when / then
        assertThatThrownBy(() -> assertThat(me(null)).hasStatusOk()).hasStackTraceContaining("unavailable");
        assertThat(profiles()).singleElement().satisfies(profile -> assertThat(profile).containsEntry("user_id", null));
    }

    @Test
    void theQuestionIsNotAskedWhereNoProfileWaits() {

        // when
        assertThat(me(null)).hasStatusOk();

        // then
        assertThat(profiles()).singleElement()
                .satisfies(profile -> assertThat(profile).containsEntry("user_id", SUBJECT));
        verify(addresses, never()).of(organization, SUBJECT);
    }

    private void pushed(boolean active) {

        jdbc.update("""
                INSERT INTO identity_user (organization_id, display_name, email, external_id, scim_id, arrival, active,
                                           created_at, updated_at, version)
                VALUES (?, 'Iris Example', ?, 'directory-iris', ?, 'SYNCED', ?, now(), now(), 0)
                """, organization, ADDRESS, UUID.randomUUID().toString(), active);
    }

    private List<Map<String, Object>> profiles() {

        return jdbc.queryForList("SELECT user_id, email, active FROM identity_user WHERE organization_id = ?",
                organization);
    }

    private MvcTestResult me(String email) {

        return mvc.get().uri("/axonia/me").with(jwt().jwt(token -> {
            token.subject(SUBJECT).claim("org", organization).claim("name", "Iris Example");
            if (email != null) {
                token.claim("email", email);
            }
        })).exchange();
    }
}
