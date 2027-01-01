package dev.axonia.broker.adapter.out.keycloak;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

/**
 * Who belongs to a Keycloak organization, read page by page. Keycloak only counts positions, and everybody moves up
 * when somebody before them leaves, so each page begins with the last few of the page before. A page that cannot be
 * read fails the whole reading.
 */
record KeycloakOrganizationMembers(RestClient restClient, String realm) {

    static final int PAGE = 100;

    private static final int OVERLAP = 10;

    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {
    };

    List<Map<String, Object>> all(String organizationId) {

        return matching("", organizationId);
    }

    List<Map<String, Object>> managed(String organizationId) {

        return matching("membershipType=MANAGED&", organizationId);
    }

    private List<Map<String, Object>> matching(String condition, String organizationId) {

        var members = new LinkedHashMap<Object, Map<String, Object>>();
        var first = 0;
        List<Map<String, Object>> page;
        do {
            page = restClient.get()
                    .uri("/admin/realms/{realm}/organizations/{id}/members?" + condition + "first={first}&max={max}",
                            realm, organizationId, first, PAGE)
                    .retrieve().requiredBody(LIST);
            page.forEach(member -> members.put(member.get("id"), member));
            first += PAGE - OVERLAP;
        } while (page.size() == PAGE);
        return List.copyOf(members.values());
    }
}
