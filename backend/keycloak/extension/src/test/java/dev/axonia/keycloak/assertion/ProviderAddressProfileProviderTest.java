package dev.axonia.keycloak.assertion;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.keycloak.component.ComponentModel;
import org.keycloak.models.KeycloakContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.representations.userprofile.config.UPConfig;
import org.keycloak.userprofile.AttributeValidatorMetadata;
import org.keycloak.userprofile.Attributes;
import org.keycloak.userprofile.UserProfileContext;
import org.keycloak.userprofile.UserProfileMetadata;
import org.keycloak.validate.ValidatorConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.keycloak.userprofile.UserProfileContext.IDP_REVIEW;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProviderAddressProfileProviderTest {

    private final KeycloakSession session = mock(KeycloakSession.class);
    private final RealmModel realm = mock(RealmModel.class);
    private final UserModel user = mock(UserModel.class);
    private ProviderAddressProfileProvider sut;

    @BeforeEach
    void aRealmWithAProfile() {

        var context = mock(KeycloakContext.class);
        when(session.getContext()).thenReturn(context);
        when(context.getRealm()).thenReturn(realm);
        var profile = new ComponentModel();
        profile.setProviderId("declarative-user-profile");
        profile.setNote("kc.parsed.up.config", new UPConfig());
        when(realm.getComponentsStream(null, "org.keycloak.userprofile.UserProfileProvider"))
                .thenAnswer(call -> Stream.of(profile));
        when(user.getId()).thenReturn("user-id");
        sut = (ProviderAddressProfileProvider) new ProviderAddressProfileProviderFactory().create(session);
    }

    @Test
    void theFactoryTakesThePlaceOfKeycloaksOwn() {

        var factory = new ProviderAddressProfileProviderFactory();

        assertThat(factory.getId()).isEqualTo("declarative-user-profile");
        assertThat(factory.order()).isGreaterThan(1);
    }

    @Test
    void somebodyArrivingIsAskedForNeitherAddressNorName() {

        var attributes = profile(IDP_REVIEW, null);

        for (var name : List.of("email", "username")) {
            assertThat(attributes.isReadOnly(name)).isTrue();
            assertThat(attributes.isRequired(name)).isFalse();
            assertThat(attributes.getReadable()).doesNotContainKey(name);
            assertThat(attributes.getMetadata(name).getValidators()).isNullOrEmpty();
        }
    }

    @ParameterizedTest
    @EnumSource(names = {"UPDATE_PROFILE", "UPDATE_EMAIL", "ACCOUNT"})
    void nobodyNeedsOrTypesAnAddress(UserProfileContext context) {

        for (var owner : Arrays.asList(user, null)) {
            var attributes = profile(context, owner);
            assertThat(attributes.isReadOnly("email")).isTrue();
            assertThat(attributes.isRequired("email")).isFalse();
            assertThat(attributes.isReadOnly("username")).isTrue();
        }
    }

    @ParameterizedTest
    @EnumSource(names = {"USER_API", "REGISTRATION", "SCIM"})
    void anAdministratorAndSomebodyRegisteringDecideForThemselves(UserProfileContext context) {
        assertAsBefore(profile(context, user));
    }

    @ParameterizedTest
    @EnumSource
    void theRealmOfTheAdministratorsIsAsBefore(UserProfileContext context) {

        when(realm.getName()).thenReturn("master");

        assertAsBefore(profile(context, user));
    }

    private static void assertAsBefore(Attributes attributes) {

        assertThat(attributes.isReadOnly("email")).isFalse();
        assertThat(attributes.isRequired("email")).isTrue();
        assertThat(attributes.getMetadata("email").getValidators()).hasSize(1);
    }

    private Attributes profile(UserProfileContext context, UserModel owner) {

        var metadata = new UserProfileMetadata(context);
        for (var name : List.of("email", "username")) {
            metadata.addAttribute(name, 0, new AttributeValidatorMetadata("validator", ValidatorConfig.EMPTY));
        }
        return sut.createAttributes(context, Map.of(), owner, metadata);
    }
}
