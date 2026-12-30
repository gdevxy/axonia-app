package dev.axonia.shared.adapter.in.security;

import org.jspecify.annotations.Nullable;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

/**
 * Refuses a token from the identity provider that carries the RFC 8693 {@code act} claim, then converts it with the
 * edition's converter, or as the resource server's default would where an edition supplies none. Every request axonia
 * serves is taken as the person's own, so a token somebody else acts through is no sign-in here.
 */
public final class OwnSignInJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final String ACTOR_CLAIM = "act";

    private final Converter<Jwt, ? extends AbstractAuthenticationToken> delegate;

    public OwnSignInJwtConverter(@Nullable Converter<Jwt, ? extends AbstractAuthenticationToken> delegate) {

        this.delegate = delegate == null ? new JwtAuthenticationConverter() : delegate;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt source) {

        if (source.hasClaim(ACTOR_CLAIM)) {
            throw new InvalidBearerTokenException(
                    "Only a person's own sign-in is accepted, and this token acts for somebody.");
        }
        return delegate.convert(source);
    }
}
