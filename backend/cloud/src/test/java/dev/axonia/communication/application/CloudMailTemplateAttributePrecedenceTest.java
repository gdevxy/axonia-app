package dev.axonia.communication.application;

import java.util.List;

/** {@link MailTemplateAttributePrecedenceTest} over cloud's own mail templates. */
class CloudMailTemplateAttributePrecedenceTest extends MailTemplateAttributePrecedenceTest {

    @Override
    protected List<String> templates() {

        return List.of("sso-credential-expiring.html", "sso-credential-expiring.txt");
    }
}
