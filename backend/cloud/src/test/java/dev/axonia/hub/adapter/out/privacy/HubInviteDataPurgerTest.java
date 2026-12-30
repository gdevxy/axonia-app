package dev.axonia.hub.adapter.out.privacy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import dev.axonia.hub.adapter.out.persistence.CommunityInviteRepository;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class HubInviteDataPurgerTest {

    @Mock
    private CommunityInviteRepository repository;

    @InjectMocks
    private HubInviteDataPurger sut;

    @Test
    void purge_deletesTheOrganizationsInvites() {
        // when
        sut.purge("rust-hub");

        // then
        verify(repository).deleteByOrganizationId("rust-hub");
    }
}
