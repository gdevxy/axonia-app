package dev.axonia.departure.configuration;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import dev.axonia.departure.adapter.in.web.DepartedMemberFilter;
import dev.axonia.departure.api.Departures;
import dev.axonia.shared.api.tenancy.OrganizationResolver;
import tools.jackson.databind.json.JsonMapper;

/**
 * Between two filters: after {@code OrganizationLifecycleFilter}, because a suspended Organization is off for
 * everybody, and before {@code UserProvisioningFilter}, because a profile must not come back for somebody who is out. A
 * bean of a registration rather than a {@code @Component}, which every {@code @WebMvcTest} slice would pick up.
 */
@Configuration
class DepartedMemberFilterConfig {

    @Bean
    FilterRegistrationBean<DepartedMemberFilter> departedMemberFilter(OrganizationResolver resolver,
            Departures departures, JsonMapper jsonMapper) {

        var registration = new FilterRegistrationBean<>(new DepartedMemberFilter(resolver, departures, jsonMapper));
        registration.setOrder(Ordered.LOWEST_PRECEDENCE - 1);
        return registration;
    }
}
