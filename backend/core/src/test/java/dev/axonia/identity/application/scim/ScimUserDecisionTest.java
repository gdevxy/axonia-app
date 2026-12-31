package dev.axonia.identity.application.scim;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.context.ApplicationEventPublisher;

import dev.axonia.identity.api.DirectoryDecision;
import dev.axonia.identity.api.spi.DirectorySubjects;
import dev.axonia.identity.application.FixedNamePatterns;
import dev.axonia.identity.application.SuccessionAdoption;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.domain.UserAccount;
import dev.axonia.organization.api.OrganizationRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** When a directory's write says whether somebody is in, how it may say it, and the lock every write takes first. */
@MockitoSettings
class ScimUserDecisionTest {

    private static final ScimPrincipal PRINCIPAL = new ScimPrincipal("northwind");
    private static final String SCIM_ID = "scim-7";
    private static final String ACTIVE = "active";
    private static final String QUALIFIED_ACTIVE = "urn:ietf:params:scim:schemas:core:2.0:User:active";

    @Mock
    private UserStore users;

    @Mock
    private SuccessionAdoption successions;

    @Mock
    private DirectorySubjects directorySubjects;

    @Mock
    private ApplicationEventPublisher events;

    @Mock
    private OrganizationRegistry organizations;

    private ScimUserService sut;

    @BeforeEach
    void setUp() {

        sut = new ScimUserService(users, new ScimUserMapper(), successions,
                new DirectorySubjectClaim(directorySubjects, users), events, FixedNamePatterns.none(), organizations);
        lenient().when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static Stream<Arguments> everyWrite() {

        return Stream.of(argumentSet("create", write(sut -> sut.create(PRINCIPAL, person(null)))),
                argumentSet("replace", write(sut -> sut.replace(PRINCIPAL, SCIM_ID, person(null)))),
                argumentSet("patch", write(sut -> sut.patch(PRINCIPAL, SCIM_ID, patch("displayName", "Ada")))),
                argumentSet("delete", write(sut -> sut.delete(PRINCIPAL, SCIM_ID))));
    }

    @ParameterizedTest
    @MethodSource("everyWrite")
    void everyWriteLocksTheMembershipBeforeItReads(Consumer<ScimUserService> write) {

        // given
        lenient().when(users.findByOrganizationIdAndScimId("northwind", SCIM_ID)).thenReturn(ada(true));
        when(organizations.lockMembership("northwind")).thenAnswer(_ -> {
            verifyNoInteractions(users, successions);
            return null;
        });

        // when
        write.accept(sut);

        // then
        verify(organizations).lockMembership("northwind");
        verify(users).save(any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aPushThatSaysNothingAboutActiveDecidesNothing(boolean active) {

        // given
        when(users.findByOrganizationIdAndScimId("northwind", SCIM_ID)).thenReturn(ada(active));

        // when
        sut.patch(PRINCIPAL, SCIM_ID, patch("displayName", "Ada L."));
        sut.patch(PRINCIPAL, SCIM_ID, patch(ACTIVE, null));
        sut.replace(PRINCIPAL, SCIM_ID, person(null));

        // then
        verify(events, never()).publishEvent(any(Object.class));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aPushThatStatesActiveDecidesAlsoWhereItChangesNothing(boolean active) {

        // given
        when(users.findByOrganizationIdAndScimId("northwind", SCIM_ID)).thenReturn(ada(active));

        // when
        sut.patch(PRINCIPAL, SCIM_ID, patch(ACTIVE, active));
        sut.replace(PRINCIPAL, SCIM_ID, person(active));

        // then
        verify(events, times(2)).publishEvent(decision(active));
    }

    @Test
    void aDeletionDecidesAlsoForSomebodyAlreadyOff() {

        // given
        when(users.findByOrganizationIdAndScimId("northwind", SCIM_ID)).thenReturn(ada(false));

        // when
        sut.delete(PRINCIPAL, SCIM_ID);

        // then
        verify(events).publishEvent(decision(false));
    }

    @Test
    void aNewPersonWithASubjectIsDecidedOnWhateverThePushSays() {

        // given
        when(directorySubjects.subjectOf("directory-ada")).thenReturn(Optional.of("ada"));

        // when
        sut.create(PRINCIPAL, person(null));

        // then
        verify(events).publishEvent(decision(true));
    }

    @Test
    void anAdoptedPersonIsDecidedOnOnlyWhereThePushStatesIt() {

        // given
        when(successions.adopt(any(), any())).thenReturn(ada(true));

        // when
        sut.create(PRINCIPAL, person(null));
        verify(events, never()).publishEvent(any(Object.class));
        sut.create(PRINCIPAL, person(true));

        // then
        verify(events).publishEvent(decision(true));
    }

    private static Stream<Arguments> readableValues() {

        return Stream.of(Arguments.of(ACTIVE, false, false), Arguments.of(ACTIVE, "False", false),
                Arguments.of(ACTIVE, "false", false), Arguments.of(QUALIFIED_ACTIVE, false, false),
                Arguments.of(QUALIFIED_ACTIVE, "False", false), Arguments.of(ACTIVE, true, true),
                Arguments.of(ACTIVE, "True", true), Arguments.of(QUALIFIED_ACTIVE, "True", true));
    }

    @ParameterizedTest
    @MethodSource("readableValues")
    void activeIsReadAsABooleanOrItsName(String path, Object value, boolean expected) {

        // given
        when(users.findByOrganizationIdAndScimId("northwind", SCIM_ID)).thenReturn(ada(!expected));

        // when
        sut.patch(PRINCIPAL, SCIM_ID, patch(path, value));

        // then
        var saved = ArgumentCaptor.forClass(UserAccount.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().active()).isEqualTo(expected);
    }

    private static Stream<Object> unreadableValues() {

        return Stream.of("maybe", "", "0", 0, 1, List.of(false));
    }

    @ParameterizedTest
    @MethodSource("unreadableValues")
    void anyOtherValueOfActiveIsRefused(Object value) {

        // given
        when(users.findByOrganizationIdAndScimId("northwind", SCIM_ID)).thenReturn(ada(true));
        var patch = patch(ACTIVE, value);

        // when / then
        assertThatThrownBy(() -> sut.patch(PRINCIPAL, SCIM_ID, patch)).isInstanceOf(ScimException.class)
                .extracting("scimType").isEqualTo("invalidValue");
        verify(users, never()).save(any());
    }

    private static Consumer<ScimUserService> write(Consumer<ScimUserService> write) {

        return write;
    }

    private static Optional<UserAccount> ada(boolean active) {

        return Optional.of(UserAccount.builder().id(7L).organizationId("northwind").scimId(SCIM_ID).userId("ada")
                .email("ada@example.test").receivedName("Ada").displayName("Ada").active(active).build());
    }

    private static ScimUser person(Boolean active) {

        return ScimUser.builder().userName("ada@example.test").externalId("directory-ada").displayName("Ada")
                .active(active).build();
    }

    private static ScimPatchRequest patch(String path, Object value) {

        return ScimPatchRequest.of(List.of(new ScimPatchOperation("replace", path, value)));
    }

    private static DirectoryDecision decision(boolean active) {

        return new DirectoryDecision("northwind", "ada", active);
    }
}
