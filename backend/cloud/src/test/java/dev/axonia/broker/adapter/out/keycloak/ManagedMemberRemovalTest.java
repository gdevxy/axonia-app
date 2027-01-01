package dev.axonia.broker.adapter.out.keycloak;

import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import dev.axonia.shared.api.error.ConflictException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A person who arrived through a company login is a managed member, and Keycloak deletes the whole account of a managed
 * member it removes.
 */
@Tag("integration")
class ManagedMemberRemovalTest extends ManagedMemberDrive {

    private final KeycloakHubOrganizationsAdapter sut = new KeycloakHubOrganizationsAdapter(SERVICE_ACCOUNT, PROPS);

    @Test
    void removingAManagedMemberKeepsTheirAccount() throws Exception {

        // given
        var person = newColleague();
        var subject = signIn(person);
        assertThat(membershipType(subject)).isEqualTo("MANAGED");

        // when
        sut.removeMember(COMPANY, subject);

        // then
        assertThat(status("/admin/realms/" + PLATFORM + "/users/" + subject)).isEqualTo(HttpStatus.OK);
        assertThat(isMember(subject)).isFalse();
    }

    @Test
    void theirSubjectIsTheSameAtTheNextCompanyLogin() throws Exception {

        // given
        var person = newColleague();
        var subject = signIn(person);

        // when
        sut.removeMember(COMPANY, subject);

        // then
        assertThat(signIn(person)).isEqualTo(subject);
    }

    @Test
    void theNextCompanyLoginDoesNotAddThemAgain() throws Exception {

        // given
        var person = newColleague();
        var subject = signIn(person);
        sut.removeMember(COMPANY, subject);

        // when
        var next = signIn(person);

        // then
        assertThat(next).isEqualTo(subject);
        assertThat(isMember(subject)).isFalse();
    }

    @Test
    void lettingBackInMakesThemAMemberAgain() throws Exception {

        // given
        var person = newColleague();
        var subject = signIn(person);
        sut.removeMember(COMPANY, subject);

        // when
        sut.addMember(companyId, subject);

        // then
        assertThat(isMember(subject)).isTrue();
        assertThat(signIn(person)).isEqualTo(subject);
        assertThat(isMember(subject)).isTrue();
    }

    @Test
    void somebodyWhoseAccountIsGoneCannotBeLetBackIn() {

        // when / then
        assertThatThrownBy(() -> sut.addMember(companyId, UUID.randomUUID().toString()))
                .isInstanceOf(ConflictException.class).extracting("code").isEqualTo("account_gone");
    }

    @Test
    void removingSomebodyWhoIsNoMemberIsQuiet() throws Exception {

        // given
        var subject = signIn(newColleague());
        sut.removeMember(COMPANY, subject);

        // when / then
        assertThatCode(() -> sut.removeMember(COMPANY, subject)).doesNotThrowAnyException();
    }
}
