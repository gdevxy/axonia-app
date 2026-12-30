package dev.axonia.departure.adapter.in.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

import dev.axonia.departure.application.DepartureTestSupport;
import dev.axonia.identity.adapter.in.web.UserProvisioningFilter;
import dev.axonia.organization.adapter.in.web.OrganizationLifecycleFilter;

import static org.assertj.core.api.Assertions.assertThat;

class DepartureFilterOrderTest extends DepartureTestSupport {

    @Autowired
    private FilterRegistrationBean<OrganizationLifecycleFilter> lifecycle;

    @Autowired
    private FilterRegistrationBean<DepartedMemberFilter> departure;

    @Autowired
    private FilterRegistrationBean<UserProvisioningFilter> provisioning;

    @Test
    void itRunsAfterTheLifecycleAndBeforeProvisioning() {

        assertThat(departure.getOrder()).isGreaterThan(lifecycle.getOrder()).isLessThan(provisioning.getOrder());
    }
}
