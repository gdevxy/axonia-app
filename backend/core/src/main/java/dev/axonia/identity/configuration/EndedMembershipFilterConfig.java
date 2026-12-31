package dev.axonia.identity.configuration;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import dev.axonia.identity.adapter.in.web.EndedMembershipFilter;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.application.EndedMembershipCheck;
import dev.axonia.shared.api.tenancy.OrganizationResolver;
import tools.jackson.databind.json.JsonMapper;

/**
 * Between two filters: after {@code OrganizationLifecycleFilter}, because a suspended Organization is off for
 * everybody, and before {@code UserProvisioningFilter}, because a profile must not come back for somebody who is out. A
 * bean of a registration rather than a {@code @Component}, which every {@code @WebMvcTest} slice would pick up.
 */
@Configuration
public class EndedMembershipFilterConfig {

    @Bean
    FilterRegistrationBean<EndedMembershipFilter> endedMembershipFilter(OrganizationResolver resolver,
            EndedMembershipCheck check, ClaimsReader claimsReader, JsonMapper jsonMapper) {

        var registration = new FilterRegistrationBean<>(
                new EndedMembershipFilter(resolver, check, claimsReader, jsonMapper));
        registration.setOrder(Ordered.LOWEST_PRECEDENCE - 1);
        return registration;
    }
}
