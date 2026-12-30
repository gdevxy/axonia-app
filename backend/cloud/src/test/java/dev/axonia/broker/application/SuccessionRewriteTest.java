package dev.axonia.broker.application;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.adapter.out.keycloak.AliasLinkingProbeTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The backend twin of {@code dev.axonia.keycloak.linking.SuccessionMatch#addressToLookFor}.
 *
 * <p>
 * The two cannot share code across the process boundary, so both exist and each is tested on its own side. Nothing
 * proves them against each other: {@link AliasLinkingProbeTest} is a backend test but reaches {@code SuccessionMatch}
 * only through a live Keycloak container with the extension jar deployed, never on this module's classpath, so no test
 * loads both and none can. {@link SuccessionRewrite}'s javadoc enumerates every axis on which they deliberately differ,
 * and these drives pin this side of each one - the first of them below, and the scoping one it records as closed pinned
 * by the drive that a domain nobody declared a rewrite for is left alone.
 */
class SuccessionRewriteTest {

    private static final Map<String, String> REWRITE = Map.of("new.ch", "old.ch");

    @Test
    void aDomainNobodyDeclaredARewriteForLeavesTheAddressAlone() {

        assertThat(SuccessionRewrite.candidateAddress("ada@untouched.ch", REWRITE)).contains("ada@untouched.ch");
    }

    @Test
    void anOpenSuccessionWithNoRewriteAtAllStillLooksForTheAddressItself() {

        assertThat(SuccessionRewrite.candidateAddress("ada@acme.ch", Map.of())).contains("ada@acme.ch");
    }

    @Test
    void aDeclaredRewriteSwapsTheDomain() {

        assertThat(SuccessionRewrite.candidateAddress("ada@new.ch", REWRITE)).contains("ada@old.ch");
    }

    @Test
    void theComparisonIsCaseInsensitiveOnBothSides() {

        assertThat(SuccessionRewrite.candidateAddress("  Ada@NEW.CH  ", Map.of("New.Ch ", " OLD.CH")))
                .contains("ada@old.ch");
    }

    @Test
    void aRewriteNamingNoDomainIsNoRewrite() {

        assertThat(SuccessionRewrite.candidateAddress("ada@new.ch", Map.of("new.ch", "  "))).contains("ada@new.ch");
    }

    @Test
    void aNullRewriteTargetIsNoRewrite() {

        var rewrites = new HashMap<String, String>();
        rewrites.put("new.ch", null);

        assertThat(SuccessionRewrite.candidateAddress("ada@new.ch", rewrites)).contains("ada@new.ch");
    }

    @Test
    void anAddressWithNoDomainYieldsNothing() {

        assertThat(SuccessionRewrite.candidateAddress("ada", REWRITE)).isEmpty();
    }

    @Test
    void anAddressWithNothingBeforeOrAfterTheAtSignYieldsNothing() {

        assertThat(SuccessionRewrite.candidateAddress("@new.ch", REWRITE)).isEmpty();
        assertThat(SuccessionRewrite.candidateAddress("ada@", REWRITE)).isEmpty();
    }

    @Test
    void aBlankAddressYieldsNothing() {

        assertThat(SuccessionRewrite.candidateAddress(null, REWRITE)).isEmpty();
        assertThat(SuccessionRewrite.candidateAddress("   ", REWRITE)).isEmpty();
    }

    @Test
    void theLastAtSignIsTheOneThatSeparatesTheDomain() {

        assertThat(SuccessionRewrite.candidateAddress("ada@b@new.ch", REWRITE)).contains("ada@b@old.ch");
    }
}
