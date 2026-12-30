package dev.axonia.identity.adapter.out.organization;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.identity.adapter.out.persistence.UserRepository;
import dev.axonia.identity.api.EndedMemberships;
import dev.axonia.identity.api.FixedEndedMemberships;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class DirectoryHeadcountAdapterTest {

    private static final String ORGANIZATION = "default";

    @Mock
    private UserRepository userRepository;

    private final Set<String> ended = new HashSet<>();

    @Spy
    private EndedMemberships endedMemberships = FixedEndedMemberships.of(ended);

    @InjectMocks
    private DirectoryHeadcountAdapter sut;

    @Test
    void presentMembers_countsTheOrganizationsDirectory() {

        // given
        when(userRepository.countPresentByOrganizationId(ORGANIZATION)).thenReturn(4L);

        // when
        var result = sut.presentMembers(ORGANIZATION);

        // then
        assertThat(result).isEqualTo(4L);
    }

    @Test
    void presentMembers_leavesOutWhoeverIsActiveThoughTheirMembershipEnded() {

        // given
        ended.add("bob");
        when(userRepository.countPresentByOrganizationId(ORGANIZATION)).thenReturn(4L);
        when(userRepository.countPresentAmong(ORGANIZATION, Set.of("bob"))).thenReturn(1L);

        // when
        var result = sut.presentMembers(ORGANIZATION);

        // then
        assertThat(result).isEqualTo(3L);
    }
}
