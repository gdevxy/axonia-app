package dev.axonia.keycloak.assertion;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

class GitHubAddressesTest {

    private static final String PRIMARY = "{\"email\":\"p@x.example\",\"primary\":true,\"verified\":%s}";
    private static final String OTHER = "{\"email\":\"o@x.example\",\"primary\":false,\"verified\":%s}";

    @ParameterizedTest
    @CsvSource({"O@x.example,true,true,o@x.example", "o@x.example,true,false,p@x.example", ",true,true,p@x.example",
            "gone@x.example,true,true,p@x.example", "o@x.example,false,false,", ",false,true,"})
    void theVerifiedOneTheyShowOrElseTheVerifiedPrimary(String shown, boolean primary, boolean other, String kept)
            throws IOException {

        var listed = new ObjectMapper().readTree("[" + PRIMARY.formatted(primary) + "," + OTHER.formatted(other)
                + ",{\"email\":null,\"primary\":true,\"verified\":true}]");

        assertThat(GitHubAddresses.verified(listed, shown)).isEqualTo(kept);
    }
}
