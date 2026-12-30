package dev.axonia.broker.application;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A customer's declaration that people arriving through this connection used to arrive through another of theirs.
 *
 * <p>
 * {@code rewrites} maps one of this connection's routable domains to the predecessor's domain those addresses came
 * from. A domain absent from the map kept its addresses, and a member arriving on it is looked for under the address
 * they asserted. An absent map is the same statement as an empty one, so it is normalised rather than refused - which
 * is why it carries no {@code @NotNull}: a constraint the constructor has already made unreachable would read as a rule
 * and enforce nothing.
 *
 * <p>
 * {@code predecessorConnectionId} is an id and never an alias, and that is not a style choice. The Keycloak
 * authenticator trusts the alias it finds in {@code axonia.succeeds} and cannot check whose connection it names, so the
 * alias it is eventually given must be read from a row this Organization owns rather than from anything a request
 * carried. An id is the narrowest thing a caller can say that {@link SuccessionService} can then resolve under the
 * Organization's own scope.
 */
public record DeclareSuccessionRequest(@NotNull Long predecessorConnectionId, @NotNull Instant closesAt,
        @Size(max = 20) Map<String, @NotBlank @Size(max = 253) String> rewrites) {

    /**
     * A copy, because a {@code Map} component the caller still holds is what trips SpotBugs' {@code EI_EXPOSE_REP} -
     * and {@link Map#copyOf}, written out here rather than behind a helper, because that call in the constructor's own
     * body is the immutability SpotBugs recognises.
     *
     * <p>
     * The empty string in place of a null value is what makes that copy safe to take. {@code Map.copyOf} throws on a
     * null value, and this constructor runs inside Jackson, <em>before</em> bean validation: a body carrying
     * {@code {"new.ch": null}} used to die here as an unhandled {@link NullPointerException} and answer 500 for what is
     * plainly a malformed request. Substituting the empty string lets the same body reach the {@code @NotBlank} on the
     * map's values, which has something to say about it, and answers 400.
     */
    public DeclareSuccessionRequest {
        var copy = new LinkedHashMap<String, String>();
        if (rewrites != null) {
            rewrites.forEach((domain, succeeded) -> copy.put(domain, succeeded == null ? "" : succeeded));
        }
        rewrites = Map.copyOf(copy);
    }
}
