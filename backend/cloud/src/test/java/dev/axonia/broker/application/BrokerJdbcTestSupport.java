package dev.axonia.broker.application;

import org.springframework.context.annotation.Import;

import dev.axonia.JdbcTestSupport;
import dev.axonia.broker.adapter.out.persistence.JdbcConnectionTestTicketStore;
import dev.axonia.broker.adapter.out.persistence.JdbcEmailDomainClaimStore;
import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionDomainStore;
import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionStore;
import dev.axonia.broker.adapter.out.persistence.JdbcSuccessionLinkStore;

/**
 * Broker's persistence adapters as the beans they are in production, behind their own transactional proxies, for the
 * application classes these tests drive over real Postgres. One {@code @Import} set for all of them, so they share one
 * cached context and one pool against the shared container rather than one each.
 */
@Import({JdbcSsoConnectionStore.class, JdbcSsoConnectionDomainStore.class, JdbcConnectionTestTicketStore.class,
        JdbcEmailDomainClaimStore.class, JdbcSuccessionLinkStore.class})
abstract class BrokerJdbcTestSupport extends JdbcTestSupport {
}
