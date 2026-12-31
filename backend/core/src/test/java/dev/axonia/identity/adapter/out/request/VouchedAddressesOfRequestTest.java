package dev.axonia.identity.adapter.out.request;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import dev.axonia.identity.api.spi.ArrivingAddresses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class VouchedAddressesOfRequestTest {

    @Mock
    private ArrivingAddresses first;

    @Mock
    private ArrivingAddresses second;

    private VouchedAddressesOfRequest sut;

    @BeforeEach
    void setUp() {

        sut = new VouchedAddressesOfRequest(List.of(first, second));
    }

    @AfterEach
    void leaveTheRequest() {

        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void everySourceIsHeardOncePerRequest() {

        // given
        newRequest();
        when(first.of("northwind", "alice")).thenReturn(List.of("a@example.test", "b@example.test"));
        when(second.of("northwind", "alice")).thenReturn(List.of("b@example.test", "c@example.test"));

        // when / then
        assertThat(sut.of("northwind", "alice")).containsExactly("a@example.test", "b@example.test", "c@example.test");
        assertThat(sut.of("northwind", "alice")).hasSize(3);
        verify(first).of("northwind", "alice");
        newRequest();
        sut.of("northwind", "alice");
        verify(first, times(2)).of("northwind", "alice");
    }

    @Test
    void anAnswerIsOnlyEverAboutOnePersonInOneOrganization() {

        // given
        newRequest();
        when(first.of("northwind", "alice")).thenReturn(List.of("alice@example.test"));
        when(first.of("northwind", "bob")).thenReturn(List.of("bob@example.test"));

        // when / then
        assertThat(sut.of("northwind", "alice")).containsExactly("alice@example.test");
        assertThat(sut.of("northwind", "bob")).containsExactly("bob@example.test");
        assertThat(sut.of("elsewhere", "bob")).isEmpty();
    }

    @Test
    void aFailureIsNotAnAnswerAndIsNotKept() {

        // given
        newRequest();
        when(first.of("northwind", "alice")).thenThrow(new IllegalStateException("unavailable"))
                .thenReturn(List.of("alice@example.test"));

        // when / then
        assertThatThrownBy(() -> sut.of("northwind", "alice")).hasMessage("unavailable");
        assertThat(sut.of("northwind", "alice")).containsExactly("alice@example.test");
    }

    @Test
    void withoutARequestEveryQuestionIsAsked() {

        // when
        sut.of("northwind", "alice");
        sut.of("northwind", "alice");

        // then
        verify(first, times(2)).of("northwind", "alice");
    }

    @Test
    void anEditionMayContributeNone() {

        assertThat(new VouchedAddressesOfRequest(List.of()).of("northwind", "alice")).isEmpty();
    }

    private static void newRequest() {

        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }
}
