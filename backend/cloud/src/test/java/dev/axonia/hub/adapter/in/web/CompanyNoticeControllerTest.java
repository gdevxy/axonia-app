package dev.axonia.hub.adapter.in.web;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.hub.application.CompanyNotice;
import dev.axonia.hub.application.CompanyNotices;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@WebMvcTest(controllers = CompanyNoticeController.class)
class CompanyNoticeControllerTest extends ControllerTestSupport {

    private static final String URI = "/axonia/companies/current/notice";

    @MockitoBean
    private CompanyNotices notices;

    @Test
    void aNoticeNamesTheCommunityAndTheCompany() {

        // given
        when(notices.mine()).thenReturn(Optional.of(new CompanyNotice("Platform Guild", "Northwind")));

        // when / then
        mvc.get().uri(URI).assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"notice":{"communityName":"Platform Guild","companyName":"Northwind"}}
                """);
    }

    @Test
    void noNoticeIsNull() {

        // given
        when(notices.mine()).thenReturn(Optional.empty());

        // when / then
        mvc.get().uri(URI).assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo("{\"notice\":null}");
    }

    @Test
    void aNoticeIsSeen() {

        // when / then
        mvc.delete().uri(URI).assertThat().hasStatus(HttpStatus.NO_CONTENT);
        verify(notices).seen();
    }
}
