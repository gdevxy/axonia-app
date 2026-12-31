package dev.axonia.broker.application;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.MemberIdentityLinks.MemberLink;
import lombok.RequiredArgsConstructor;

/**
 * The addresses an Organization's own connections asserted for a person, whether or not their domain is proven.
 *
 * <p>
 * They say who somebody is to that Organization and nowhere else, so they answer only for matching a person to the
 * profile its directory pushed. Read from the name the identity provider keeps on the person's link: it holds an
 * {@code @} only when it is the address the connection asserted.
 */
@Component
@RequiredArgsConstructor
public class AssertedAddresses {

    private final OrganizationAliases aliases;
    private final MemberIdentityLinks links;

    public List<String> of(String organizationId, String subject) {

        var own = aliases.of(organizationId);
        return own.isEmpty() ? List.of() : assertedThrough(own, subject);
    }

    private List<String> assertedThrough(Set<String> own, String subject) {

        return links.linksOf(subject).stream().filter(link -> own.contains(link.alias())).map(MemberLink::name)
                .filter(name -> name != null && name.contains("@")).distinct().toList();
    }
}
