package dev.axonia.support.application.port.out;

import java.util.LinkedHashMap;
import java.util.Map;

import dev.axonia.support.application.ReportContext;
import dev.axonia.support.domain.Blocking;
import dev.axonia.support.domain.ReportCategory;
import dev.axonia.support.domain.ReportReference;

/** Stateful fake: records what was written so a test asserts on state rather than on interactions. */
public class FakeReportReceipts implements ReportReceipts {

    private final Map<String, String> deliveries = new LinkedHashMap<>();

    @Override
    public void recordPending(ReportReference reference, ReportContext context, ReportCategory category,
            Blocking blocking) {

        deliveries.put(reference.value(), "PENDING");
    }

    @Override
    public void settle(ReportReference reference, boolean accepted) {

        deliveries.put(reference.value(), accepted ? "ACCEPTED" : "FAILED");
    }

    public String deliveryOf(ReportReference reference) {

        return deliveries.get(reference.value());
    }

    public String onlyDelivery() {

        return deliveries.values().iterator().next();
    }

    public int count() {

        return deliveries.size();
    }
}
