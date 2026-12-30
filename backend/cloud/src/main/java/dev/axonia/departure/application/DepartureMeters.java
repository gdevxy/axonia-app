package dev.axonia.departure.application;

import java.util.List;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.metrics.MeterContribution;
import dev.axonia.shared.api.schedule.SweepHeartbeat.Sweep;

@Component
public final class DepartureMeters implements MeterContribution {

    public static final Sweep IDENTITY_REMOVAL = new Sweep("identity-removal");

    @Override
    public List<Sweep> sweeps() {

        return List.of(IDENTITY_REMOVAL);
    }
}
