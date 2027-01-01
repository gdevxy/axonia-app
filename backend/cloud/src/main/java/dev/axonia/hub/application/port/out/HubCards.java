package dev.axonia.hub.application.port.out;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import dev.axonia.hub.domain.HubCard;

/**
 * The hubs' cards, each read joined to its Organization's name. Every read runs under the caller's own RLS scope: a
 * hub's own members read its card, and a public hub's card and registry row are readable from any scope, anonymous
 * included, through their public-directory policies. Anything else is absent. Every write joins the caller's
 * transaction and runs under the hub's own RLS scope.
 */
public interface HubCards {

    Optional<HubCard> card(String organizationId);

    List<HubCard> cards(Collection<String> organizationIds);

    /** The public directory: public hubs whose name contains {@code query}, ignoring case, busiest first. */
    List<HubCard> publicCards(String query);

    /** One public hub's card; empty for unknown, private, or enterprise ids (deliberately indistinguishable). */
    Optional<HubCard> publicCard(String organizationId);

    /** One public hub by its vanity address; empty for unknown, private, or enterprise addresses alike. */
    Optional<HubCard> publicCardByAddress(String address);

    /** True when a public hub already claims this vanity address. */
    boolean publicAddressTaken(String address);

    /** Inserts a newly registered hub's card. The card's name lives on its Organization and is not stored here. */
    void add(HubCard card);

    void updateTagline(String organizationId, String tagline);

    /** Nothing to do where there is no card any more. */
    void updateLook(String organizationId, String badgeKey, String accentColor, Instant at);

    void remove(String organizationId);

    void incrementMemberCount(String organizationId, Instant at);

    /** Floored at zero. */
    void decrementMemberCount(String organizationId, Instant at);
}
