package dev.axonia.hub.adapter.out.privacy;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.Classification;
import dev.axonia.shared.api.personaldata.ColumnFootprint;
import dev.axonia.shared.api.personaldata.DataCategory;
import dev.axonia.shared.api.personaldata.Disposition;
import dev.axonia.shared.api.personaldata.PersonalDataFootprint;
import dev.axonia.shared.api.personaldata.TableFootprint;

/**
 * An invite link outlives whoever created it - it is redeemed by other people long after. {@code created_by} is
 * anonymised in place rather than taking the invite's usage history with it. {@code code} never leaves an export
 * because it is a present-tense credential that still works today, not a record of anything past.
 *
 * <p>
 * {@code hub_card} describes the hub itself, as the public directory shows it, and nobody's personal data: its member
 * count is a tally, not a list. {@code company_space} says how a company came into being, and not who opened it.
 * {@code company_space_notice} names whoever has not seen yet that their community became a company, and is gone once
 * they have.
 */
@Component
public class HubPersonalDataFootprint implements PersonalDataFootprint {

    static final String COMMUNITY_INVITE = "community_invite";

    static final String CREATED_BY = "created_by";

    static final String COMPANY_SPACE_NOTICE = "company_space_notice";

    static final String SUBJECT = "subject";

    @Override
    public List<TableFootprint> tables() {

        return List.of(TableFootprint.builder().table(COMMUNITY_INVITE).category(DataCategory.ACCESS_AND_SECURITY)
                .personal(List.of(new ColumnFootprint(CREATED_BY, Classification.SUBJECT, Disposition.ANONYMISE)))
                .notPersonal(Set.of("id", "organization_id", "code", "expires_at", "max_uses", "use_count",
                        "revoked_at", "created_at", "updated_at", "version"))
                .exportedContext(
                        Set.of("expires_at", "max_uses", "use_count", "revoked_at", "created_at", "updated_at"))
                .build(),
                TableFootprint.builder().table("hub_card").category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of())
                        .notPersonal(Set.of("organization_id", "visibility", "tagline", "member_count", "badge_key",
                                "accent_color", "public_address", "created_at", "updated_at"))
                        .build(),
                TableFootprint.builder().table("company_space").category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of())
                        .notPersonal(Set.of("organization_id", "opened_by_person", "invite_links", "created_at",
                                "updated_at"))
                        .build(),
                TableFootprint.builder().table(COMPANY_SPACE_NOTICE).category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of(new ColumnFootprint(SUBJECT, Classification.SUBJECT, Disposition.DELETE_ROW)))
                        .notPersonal(Set.of("organization_id", "community_name", "created_at"))
                        .exportedContext(Set.of("community_name", "created_at")).build());
    }
}
