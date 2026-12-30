package dev.axonia;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

import dev.axonia.broker.adapter.out.privacy.BrokerMemberDataEraser;
import dev.axonia.broker.adapter.out.privacy.BrokerPersonDataEraser;
import dev.axonia.broker.adapter.out.privacy.BrokerPersonalDataExporter;
import dev.axonia.broker.adapter.out.privacy.BrokerPersonalDataFootprint;
import dev.axonia.departure.adapter.out.privacy.DepartureMemberDataEraser;
import dev.axonia.departure.adapter.out.privacy.DeparturePersonalDataExporter;
import dev.axonia.departure.adapter.out.privacy.DeparturePersonalDataFootprint;
import dev.axonia.hub.adapter.out.privacy.HubMemberDataEraser;
import dev.axonia.hub.adapter.out.privacy.HubPersonalDataExporter;
import dev.axonia.hub.adapter.out.privacy.HubPersonalDataFootprint;
import dev.axonia.retired.adapter.out.privacy.RetiredPaymentPersonDataEraser;
import dev.axonia.retired.adapter.out.privacy.RetiredPaymentPersonalDataExporter;
import dev.axonia.retired.adapter.out.privacy.RetiredPersonalDataFootprint;
import dev.axonia.ring.adapter.out.privacy.RingPersonDataEraser;
import dev.axonia.ring.adapter.out.privacy.RingPersonalDataExporter;
import dev.axonia.ring.adapter.out.privacy.RingPersonalDataFootprint;
import dev.axonia.support.adapter.out.persistence.JdbcReportReceipts;
import dev.axonia.support.adapter.out.privacy.SupportMemberDataEraser;
import dev.axonia.support.adapter.out.privacy.SupportPersonalDataExporter;
import dev.axonia.support.adapter.out.privacy.SupportPersonalDataFootprint;

/**
 * {@link FootprintTestSupport} plus the closed modules' footprints, erasers and exporters, so every Cloud
 * data-subject-rights test shares this one context. It runs on {@link AxoniaApplication}, not on the
 * {@link CoreTestApplication} its superclass names.
 *
 * <p>
 * {@code RetiredPaymentPersonDataEraser}, {@code RingPersonDataEraser} and {@code BrokerPersonDataEraser} are
 * {@code PersonDataEraser}s, like the open {@code OnboardingPersonDataEraser}: {@code PersonPurge} runs them once per
 * person rather than once per hub.
 */
@ContextConfiguration(classes = AxoniaApplication.class, inheritLocations = false)
@Import({BrokerPersonalDataFootprint.class, HubPersonalDataFootprint.class, RetiredPersonalDataFootprint.class,
        SupportPersonalDataFootprint.class, BrokerMemberDataEraser.class, BrokerPersonDataEraser.class,
        HubMemberDataEraser.class, RetiredPaymentPersonDataEraser.class, SupportMemberDataEraser.class,
        BrokerPersonalDataExporter.class, HubPersonalDataExporter.class, RetiredPaymentPersonalDataExporter.class,
        SupportPersonalDataExporter.class, DepartureMemberDataEraser.class, DeparturePersonalDataExporter.class,
        DeparturePersonalDataFootprint.class, RingPersonalDataFootprint.class, RingPersonalDataExporter.class,
        RingPersonDataEraser.class, JdbcReportReceipts.class})
public abstract class CloudFootprintTestSupport extends FootprintTestSupport {
}
