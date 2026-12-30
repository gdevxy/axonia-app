package dev.axonia;

import java.sql.SQLException;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * {@link RoleConnectedTestSupport} for the closed tables rooted at a person: every class extending it starts from none
 * of their rows. The container is shared, so one class's leftovers would otherwise fail another on execution order
 * alone. The {@code identity_user} and {@code organization} rows a class seeds are keyed by that class's own
 * Organization ids and removed by it.
 */
@SpringBootTest
public abstract class PersonRowsRoleConnectedTestSupport extends RoleConnectedTestSupport {

    @BeforeEach
    void emptyThePersonRootedTables() throws SQLException {

        asOwner("TRUNCATE standing, standing_charge, standing_card, standing_adjustment, standing_rate, "
                + "standing_discount_price, standing_discount_event, person_ring, platform_account");
    }
}
