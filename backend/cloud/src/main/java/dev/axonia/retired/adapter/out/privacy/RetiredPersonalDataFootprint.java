package dev.axonia.retired.adapter.out.privacy;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.Classification;
import dev.axonia.shared.api.personaldata.ColumnFootprint;
import dev.axonia.shared.api.personaldata.DataCategory;
import dev.axonia.shared.api.personaldata.Disposition;
import dev.axonia.shared.api.personaldata.ExportTreatment;
import dev.axonia.shared.api.personaldata.PersonalDataFootprint;
import dev.axonia.shared.api.personaldata.TableFootprint;

/**
 * The payment tables, kept until they are dropped.
 *
 * <p>
 * A row that only existed for a live holder is deleted with the person. A charge and an adjustment are anonymised
 * instead: what was earned stays, who paid it does not. The idempotency key spells the subject out, so it is personal
 * and is rebuilt with it. The operator who created an offer stays on its record, as {@code organization.closed_by}
 * does. The company tables hold no personal column: a plan, a count, an instrument and opaque references.
 */
@Component
public class RetiredPersonalDataFootprint implements PersonalDataFootprint {

    static final String STANDING = "standing";
    static final String STANDING_CHARGE = "standing_charge";
    static final String STANDING_CARD = "standing_card";
    static final String STANDING_ADJUSTMENT = "standing_adjustment";
    static final String STANDING_RATE = "standing_rate";
    static final String STANDING_DISCOUNT_EVENT = "standing_discount_event";
    static final String STANDING_DISCOUNT_PRICE = "standing_discount_price";

    static final String SUBJECT = "subject";

    static final String CREATED_BY = "created_by";

    static final String IDEMPOTENCY_KEY = "idempotency_key";

    static final String NOTE = "note";

    @Override
    public List<TableFootprint> tables() {

        return Stream.of(personTables(), companyTables()).flatMap(List::stream).toList();
    }

    private static List<TableFootprint> personTables() {

        return List.of(
                TableFootprint.builder().table(STANDING).category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of(new ColumnFootprint(SUBJECT, Classification.SUBJECT, Disposition.DELETE_ROW)))
                        .notPersonal(Set.of("ring", "paid_through", "renewing", "currency", "started_at", "created_at",
                                "updated_at"))
                        .exportedContext(Set.of("ring", "paid_through", "renewing", "currency", "started_at")).build(),
                TableFootprint.builder().table(STANDING_CHARGE).category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of(new ColumnFootprint(SUBJECT, Classification.SUBJECT, Disposition.ANONYMISE),
                                new ColumnFootprint(IDEMPOTENCY_KEY, Classification.PERSONAL_CONTENT,
                                        Disposition.ANONYMISE, ExportTreatment.WITHHELD)))
                        .notPersonal(Set.of("id", "amount_minor", "currency", "state", "provider_transaction_id",
                                "failure_reason", "term_start", "purchased", "discount_event_id", "created_at",
                                "updated_at"))
                        .exportedContext(Set.of("amount_minor", "currency", "state", "term_start", "purchased",
                                "failure_reason", "created_at"))
                        .exportedLabels(Set.of("discount")).build(),
                TableFootprint.builder().table(STANDING_CARD).category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of(new ColumnFootprint(SUBJECT, Classification.SUBJECT, Disposition.DELETE_ROW)))
                        .notPersonal(Set.of("brand", "last_four", "expiry_month", "expiry_year", "provider_customer_id",
                                "provider_subscription_id", "created_at", "updated_at"))
                        .exportedContext(Set.of("brand", "last_four", "expiry_month", "expiry_year")).build(),
                TableFootprint.builder().table(STANDING_ADJUSTMENT).category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of(new ColumnFootprint(SUBJECT, Classification.SUBJECT, Disposition.ANONYMISE)))
                        .notPersonal(Set.of("provider_adjustment_id", "provider_transaction_id", "action", "status",
                                "amount_minor", "currency", "reason", "created_at", "updated_at"))
                        .exportedContext(Set.of("action", "status", "amount_minor", "currency", "reason", "created_at"))
                        .build(),
                TableFootprint.builder().table(STANDING_RATE).category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of(new ColumnFootprint(SUBJECT, Classification.SUBJECT, Disposition.DELETE_ROW),
                                new ColumnFootprint(NOTE, Classification.PERSONAL_CONTENT, Disposition.DELETE_ROW)))
                        .notPersonal(Set.of("amount_minor", "currency", "origin", "discount_event_id", "created_at",
                                "updated_at"))
                        .exportedContext(Set.of("amount_minor", "currency", "origin", "created_at"))
                        .exportedLabels(Set.of("discount")).build(),
                TableFootprint.builder().table(STANDING_DISCOUNT_EVENT).category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of(new ColumnFootprint(CREATED_BY, Classification.SUBJECT, Disposition.RETAIN)))
                        .notPersonal(Set.of("id", "name", "public_label", "starts_on", "ends_on", "ended_at",
                                "created_at", "updated_at"))
                        .build(),
                TableFootprint.builder().table(STANDING_DISCOUNT_PRICE).category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of()).notPersonal(Set.of("discount_event_id", "currency", "amount_minor"))
                        .build());
    }

    private static List<TableFootprint> companyTables() {

        return List.of(
                TableFootprint.builder().table("organization_plan").category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of())
                        .notPersonal(Set.of("organization_id", "currency", "base_fee_minor", "included_communities",
                                "community_rate_minor", "created_at", "updated_at"))
                        .build(),
                TableFootprint.builder().table("organization_usage_day").category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of())
                        .notPersonal(Set.of("organization_id", "usage_date", "active_communities", "currency",
                                "base_fee_minor", "included_communities", "community_rate_minor", "recorded_at"))
                        .build(),
                TableFootprint.builder().table("billing_customer").category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of())
                        .notPersonal(Set.of("organization_id", "provider_customer_id", "provider_address_id",
                                "provider_business_id", "created_at", "updated_at"))
                        .build(),
                TableFootprint.builder().table("billing_payment_method").category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of())
                        .notPersonal(Set.of("organization_id", "provider_subscription_id", "provider_method_id",
                                "brand", "last_four", "expiry_month", "expiry_year", "created_at", "updated_at"))
                        .build(),
                TableFootprint.builder().table("billing_transaction").category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of())
                        .notPersonal(Set.of("organization_id", "period_start", "amount_minor", "currency", "state",
                                "idempotency_key", "provider_transaction_id", "failure_reason", "created_at",
                                "updated_at"))
                        .build(),
                TableFootprint.builder().table("billing_adjustment").category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of())
                        .notPersonal(Set.of("provider_adjustment_id", "organization_id", "provider_transaction_id",
                                "action", "status", "amount_minor", "currency", "reason", "created_at", "updated_at"))
                        .build(),
                TableFootprint.builder().table("billing_webhook_event").category(DataCategory.ACCESS_AND_SECURITY)
                        .personal(List.of()).notPersonal(Set.of("event_id", "processed_at")).build());
    }
}
