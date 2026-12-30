<#--
  Overrides base/login-idp-link-email.ftl, which keycloak.v2 never modernised: it renders three
  loose <p class="instruction"> paragraphs the v2 stylesheet has no rule for, and both of its links
  read "Click here", which fails WCAG 2.4.4 and says nothing on its own.

  Both anchors upstream point at the same ${url.loginAction}, so the two outcomes it describes are
  one control the server disambiguates. They stay two links here to keep that behaviour untouched;
  only the wording and the markup change. Message keys are Keycloak's own - see
  themes/axonia/login/messages/messages_en.properties for why, and for the reassigned roles of
  emailLinkIdp3 and emailLinkIdp5, which are the link labels now rather than trailing fragments.
-->
<#import "template.ftl" as layout>
<@layout.registrationLayout; section>
    <#if section = "header">
        ${msg("emailLinkIdpTitle", idpDisplayName)}
    <#elseif section = "form">
        <p class="ax-instruction">
            ${msg("emailLinkIdp1", idpDisplayName, brokerContext.username, realm.displayName)}
        </p>
        <ul class="ax-instruction-list">
            <li>
                <span class="ax-instruction-prompt">${msg("emailLinkIdp2")}</span>
                <a href="${url.loginAction}">${msg("emailLinkIdp3")}</a>
            </li>
            <li>
                <span class="ax-instruction-prompt">${msg("emailLinkIdp4")}</span>
                <a href="${url.loginAction}">${msg("emailLinkIdp5")}</a>
            </li>
        </ul>
    </#if>
</@layout.registrationLayout>
