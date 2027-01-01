package dev.axonia.media.adapter.out.persistence;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import dev.axonia.media.application.port.out.PendingMediaRemovals;

/** The question crosses Organizations, so the tenant-discovery pool answers it. */
@Component
class JdbcPendingMediaRemovals implements PendingMediaRemovals {

    private final JdbcClient discovery;

    JdbcPendingMediaRemovals(@Qualifier("tenantDiscoveryJdbcClient") JdbcClient discovery) {
        this.discovery = discovery;
    }

    @Override
    public List<PendingMediaRemoval> all() {

        return discovery
                .sql("SELECT organization_id, media_key FROM stored_media_removal ORDER BY requested_at, media_key")
                .query((row, _) -> new PendingMediaRemoval(row.getString("organization_id"),
                        row.getString("media_key")))
                .list();
    }
}
