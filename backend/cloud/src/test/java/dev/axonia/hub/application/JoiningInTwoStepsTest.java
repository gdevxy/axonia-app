package dev.axonia.hub.application;

import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.web.client.RestClientException;

import dev.axonia.departure.api.IdentityMembership;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class JoiningInTwoStepsTest {

    @Mock
    private IdentityMembership identityMembership;

    @Mock
    private Supplier<String> here;

    @InjectMocks
    private JoiningInTwoSteps sut;

    @Test
    void theIdentityProviderIsToldAfterwards() {

        // given
        when(here.get()).thenReturn("joined");
        when(identityMembership.confirm("rust-hub", "alice")).thenReturn(true);

        // when
        var actual = join();

        // then
        assertThat(actual).isEqualTo("joined");
        var order = Mockito.inOrder(here, identityMembership);
        order.verify(here).get();
        order.verify(identityMembership).confirm("rust-hub", "alice");
    }

    @Test
    void aStepThatFailedIsRepeatedByJoiningAgain() {

        // given
        when(here.get()).thenReturn("joined").thenThrow(new ConflictException("ALREADY_MEMBER", "Already a member"));
        when(identityMembership.confirm("rust-hub", "alice")).thenThrow(new RestClientException("kc down"))
                .thenReturn(true);

        // when / then
        assertThatThrownBy(this::join).isInstanceOf(RestClientException.class);
        assertThatThrownBy(this::join).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("ALREADY_MEMBER");
        verify(identityMembership, Mockito.times(2)).confirm("rust-hub", "alice");
    }

    @ParameterizedTest
    @ValueSource(strings = {"managed_by_directory", "account_gone"})
    void aRefusalTellsTheIdentityProviderNothing(String code) {

        // given
        when(here.get()).thenThrow(new ConflictException(code, "Refused"));

        // when / then
        assertThatThrownBy(this::join).isInstanceOf(ConflictException.class).extracting("code").isEqualTo(code);
        verifyNoInteractions(identityMembership);
    }

    @Test
    void somebodyRemovedIsNoMemberThereEither() {

        // given
        when(here.get()).thenThrow(new ForbiddenException("removed_from_organization", "Removed"));

        // when / then
        assertThatThrownBy(this::join).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(identityMembership);
    }

    @Test
    void anOrganizationDeletedMeanwhileAnswersAsTheCallerSays() {

        // given
        when(here.get()).thenReturn("joined");
        when(identityMembership.confirm("rust-hub", "alice")).thenReturn(false);

        // when / then
        assertThatThrownBy(this::join).isInstanceOf(NotFoundException.class).hasMessage("Gone");
    }

    private String join() {
        return sut.join("rust-hub", "alice", here, () -> new NotFoundException("Gone"));
    }
}
