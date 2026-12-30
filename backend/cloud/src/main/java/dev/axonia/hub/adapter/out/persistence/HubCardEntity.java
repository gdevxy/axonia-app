package dev.axonia.hub.adapter.out.persistence;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Transient;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Table;

import dev.axonia.hub.domain.HubVisibility;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/**
 * One hub's card row, keyed by its Organization's id. Implements {@link Persistable} so Spring Data JDBC can tell the
 * INSERT of a new card from an UPDATE on its assigned {@code @Id}: the caller sets {@code isNew=true} on registration.
 */
@Getter
@Builder(toBuilder = true)
@ToString
@Table("hub_card")
class HubCardEntity implements Persistable<String> {

    @Id
    private String organizationId;

    private HubVisibility visibility;

    private String tagline;

    private long memberCount;

    private String badgeKey;

    private String accentColor;

    private String publicAddress;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    /** Transient flag: set to {@code true} on first-time INSERT; {@code false} (default) for updates. */
    @Transient
    private boolean isNew;

    @Override
    public String getId() {
        return organizationId;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }
}
