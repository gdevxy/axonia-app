package dev.axonia.communication.application;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.axonia.communication.configuration.MailTemplateConfig;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The credential-expiry warning's own rendering, on both halves by hand.
 *
 * <p>
 * {@code PreviewMatchesSendTest} does not do this for a template: it proves the send path and the preview path agree
 * with each other, never that the {@code .html} and the {@code .txt} agree with each other - {@code RenderedMail} has
 * no field either could be compared through, since the two are rendered from two different files. An explicit
 * {@code rendered.text()} assertion beside every {@code rendered.html()} one is the only thing standing between a fact
 * added to the html template and a text email that silently omits it, exactly the gap {@code MailRendererTest}'s own
 * suite already guards for every other template.
 *
 * <p>
 * {@code sessionTitle} rides alongside the five facts the producer populates, carrying the same value as
 * {@code connectionName}: it is the generic headline slot {@code _shell.html}'s own {@code h1} reads (repurposed by
 * {@code organization-roundup.html} for its own quarter heading) and the one {@code NotificationEntryBuilders} reads
 * for the in-app panel row. Without it both would fall back to the literal "This session", which names the wrong kind
 * of thing for this message.
 */
class SsoCredentialExpiringMailTest {

    private static final Map<String, Object> FACTS = Map.of("sessionTitle", "Acme staff", "connectionName",
            "Acme staff", "providerName", "Microsoft Entra ID", "expiresOn", "12 March 2027", "daysRemaining", 30,
            "connectionUrl", "https://axonia.dev/settings/organization/login-methods/1");

    private MailRenderer renderer;

    @BeforeEach
    void setUp() {

        renderer = new MailRenderer(new MailTemplateConfig().mailTemplateEngine());
    }

    @Test
    void theTextRenderingCarriesEveryFactTheHtmlDoes() {

        var rendered = renderer.render("sso-credential-expiring", FACTS);

        assertThat(rendered.html()).contains("Acme staff", "Microsoft Entra ID", "12 March 2027", "30");
        assertThat(rendered.text()).contains("Acme staff", "Microsoft Entra ID", "12 March 2027", "30");
    }

    @Test
    void neitherRenderingCarriesTheSecretOrAnythingLikeIt() {

        var rendered = renderer.render("sso-credential-expiring", FACTS);

        assertThat(rendered.html()).doesNotContain("clientSecret");
        assertThat(rendered.text()).doesNotContain("clientSecret");
    }

    @Test
    void theSubjectAndHeadlineNameTheConnectionRatherThanASession() {

        var rendered = renderer.render("sso-credential-expiring", FACTS);

        assertThat(rendered.subject()).isEqualTo("SSO credential for Acme staff expires on 12 March 2027");
        assertThat(rendered.html()).doesNotContain("This session");
        assertThat(rendered.text()).doesNotContain("This session");
    }

    @Test
    void theButtonLinksToTheConnectionWhenAUrlIsGiven() {

        var rendered = renderer.render("sso-credential-expiring", FACTS);

        assertThat(rendered.html()).contains("Renew the credential")
                .contains("https://axonia.dev/settings/organization/login-methods/1");
        assertThat(rendered.text())
                .contains("Renew the credential: https://axonia.dev/settings/organization/login-methods/1");
    }

    /**
     * {@code th:replace} outranks {@code th:if} in Thymeleaf's own attribute precedence, so a condition written on the
     * same element as the inclusion never runs and the button would render for every send - one of them a link to
     * nowhere. Asserted absent rather than only asserting the positive case present, for the reason
     * {@code MailTemplateAttributePrecedenceTest} exists at all.
     */
    @Test
    void theButtonIsAbsentWithoutAUrlRatherThanLinkingToNowhere() {

        var withoutUrl = new HashMap<>(FACTS);
        withoutUrl.remove("connectionUrl");

        var rendered = renderer.render("sso-credential-expiring", withoutUrl);

        assertThat(rendered.html()).doesNotContain("Renew the credential");
        assertThat(rendered.text()).doesNotContain("Renew the credential").doesNotContain("null");
    }

    @Test
    void aSingleDayRemainingReadsAsSingularRatherThanADaysRemainCount() {

        var oneDayLeft = new HashMap<>(FACTS);
        oneDayLeft.put("daysRemaining", 1);

        var rendered = renderer.render("sso-credential-expiring", oneDayLeft);

        assertThat(rendered.html()).contains("1 day remains.").doesNotContain("1 days remain");
        assertThat(rendered.text()).contains("1 day remains.").doesNotContain("1 days remain");
    }
}
