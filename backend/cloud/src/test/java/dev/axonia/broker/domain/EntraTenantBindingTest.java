package dev.axonia.broker.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EntraTenantBindingTest {

    private static final String TENANT = "11111111-2222-3333-4444-555555555555";

    @Test
    void tenantOf_v2Issuer_returnsTheTenantSegment() {

        // when
        var actual = EntraTenantBinding.tenantOf("https://login.microsoftonline.com/" + TENANT + "/v2.0");

        // then
        assertThat(actual).contains(TENANT);
    }

    @Test
    void tenantOf_issuerWithTrailingSlash_returnsTheTenantSegment() {

        // when
        var actual = EntraTenantBinding.tenantOf("https://login.microsoftonline.com/" + TENANT + "/v2.0/");

        // then
        assertThat(actual).contains(TENANT);
    }

    @Test
    void tenantOf_stsWindowsNetEntityId_returnsTheTenantSegment() {

        // when
        var actual = EntraTenantBinding.tenantOf("https://sts.windows.net/" + TENANT + "/");

        // then
        assertThat(actual).contains(TENANT);
    }

    @Test
    void tenantOf_issuerCarryingAQueryString_ignoresIt() {

        // when
        var actual = EntraTenantBinding.tenantOf("https://login.microsoftonline.com/" + TENANT + "?x=1");

        // then
        assertThat(actual).contains(TENANT);
    }

    @Test
    void tenantOf_bareHost_returnsEmpty() {

        // when
        var actual = EntraTenantBinding.tenantOf("https://login.microsoftonline.com");

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void tenantOf_rootPathOnly_returnsEmpty() {

        // when
        var actual = EntraTenantBinding.tenantOf("https://login.microsoftonline.com/");

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void tenantOf_nullUrl_returnsEmpty() {

        // when
        var actual = EntraTenantBinding.tenantOf(null);

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void tenantOf_blankUrl_returnsEmpty() {

        // when
        var actual = EntraTenantBinding.tenantOf("   ");

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void binds_isCaseInsensitiveAndIgnoresSurroundingWhitespace() {

        // when
        var actual = EntraTenantBinding.binds("  " + TENANT.toUpperCase(java.util.Locale.ROOT) + " ",
                "https://login.microsoftonline.com/" + TENANT + "/v2.0");

        // then
        assertThat(actual).isTrue();
    }

    @Test
    void binds_multiTenantCommonPlaceholder_doesNotBind() {

        // when - 'common' names no customer tenant, so it must never satisfy the binding
        var actual = EntraTenantBinding.binds(TENANT, "https://login.microsoftonline.com/common/v2.0");

        // then
        assertThat(actual).isFalse();
    }

    // ── the host is the capability, not the path (C-1) ────────────────────────

    @Test
    void tenantOf_attackerAuthoredHost_returnsEmpty() {

        // when - an attacker names a victim tenant as the first segment of a host they control
        var actual = EntraTenantBinding.tenantOf("https://attacker.example/" + TENANT + "/v2.0");

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void tenantOf_lookalikeHostSuffixedWithTheRealOne_returnsEmpty() {

        // when - a suffix match would accept this; only an exact host comparison rejects it
        var actual = EntraTenantBinding.tenantOf("https://login.microsoftonline.com.attacker.example/" + TENANT);

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void tenantOf_sovereignCloudHost_returnsEmpty() {

        // when - Graph and the token endpoint are both pinned to the commercial cloud, so a sovereign
        // issuer would be accepted here and then minted against the wrong cloud
        var actual = EntraTenantBinding.tenantOf("https://login.microsoftonline.us/" + TENANT + "/v2.0");

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void tenantOf_malformedUrl_returnsEmptyRatherThanThrowing() {

        // when
        var actual = EntraTenantBinding.tenantOf("https://login.microsoftonline.com/ /^" + TENANT);

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void tenantOf_urlWithNoHost_returnsEmpty() {

        // when
        var actual = EntraTenantBinding.tenantOf("/" + TENANT + "/v2.0");

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void tenantOf_hostInMixedCase_returnsTheTenantSegment() {

        // when
        var actual = EntraTenantBinding.tenantOf("https://Login.MicrosoftOnline.COM/" + TENANT + "/v2.0");

        // then
        assertThat(actual).contains(TENANT);
    }

    @Test
    void tenantOf_multiTenantPlaceholderSegments_returnEmpty() {

        // when
        var common = EntraTenantBinding.tenantOf("https://login.microsoftonline.com/common/v2.0");
        var organizations = EntraTenantBinding.tenantOf("https://login.microsoftonline.com/organizations/v2.0");
        var consumers = EntraTenantBinding.tenantOf("https://login.microsoftonline.com/CONSUMERS/v2.0");

        // then
        assertThat(common).isEmpty();
        assertThat(organizations).isEmpty();
        assertThat(consumers).isEmpty();
    }

    @Test
    void binds_placeholderNamedLiterallyAsTheTenantId_doesNotBind() {

        // when - an admin setting aadTenantId to the literal 'common' would otherwise pass the equality check
        var actual = EntraTenantBinding.binds("common", "https://login.microsoftonline.com/common/v2.0");

        // then
        assertThat(actual).isFalse();
    }
}
