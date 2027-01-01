package dev.axonia;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

import dev.axonia.broker.adapter.out.privacy.BrokerDataPurger;
import dev.axonia.departure.adapter.out.privacy.DepartureDataPurger;
import dev.axonia.hub.adapter.out.privacy.CompanyNoticeDataPurger;
import dev.axonia.hub.adapter.out.privacy.HubInviteDataPurger;
import dev.axonia.retired.adapter.out.privacy.RetiredPaymentDataPurger;
import dev.axonia.support.adapter.out.privacy.SupportDataPurger;

/**
 * {@link PurgerTestSupport} plus the closed modules' purgers, on {@link AxoniaApplication} rather than the
 * {@link CoreTestApplication} its superclass names.
 *
 * <p>
 * {@link HubInviteDataPurger} was missing from the hand-maintained list until the {@code PersonalDataFootprintTest}
 * design review caught it, leaving hub's purger out of every {@code @DataJdbcTest}-backed purger test.
 */
@ContextConfiguration(classes = AxoniaApplication.class, inheritLocations = false)
@Import({BrokerDataPurger.class, CompanyNoticeDataPurger.class, DepartureDataPurger.class, HubInviteDataPurger.class,
        RetiredPaymentDataPurger.class, SupportDataPurger.class})
public abstract class CloudPurgerTestSupport extends PurgerTestSupport {
}
