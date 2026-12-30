package dev.axonia;

import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.util.ClassUtils;

import dev.axonia.access.api.FrontendPermissionCatalog;
import dev.axonia.access.api.Permission;
import dev.axonia.access.api.spi.PermissionContribution;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * No permission a closed module declares is in the open catalogue or the open roles matrix: an open build would
 * otherwise offer an administrator a permission nothing in it checks. Computed from the closed modules' own
 * contributions, so a closed module adding a permission is covered without editing this test.
 */
class ClosedPermissionsStayOutOfTheOpenCatalogTest {

    @Test
    void theOpenCatalogHoldsNoClosedPermission() {

        assertThat(closedPermissions()).as("permissions the closed modules contribute").isNotEmpty();
        assertThat(Permission.OPEN).doesNotContainAnyElementsOf(closedPermissions());
    }

    @Test
    void theOpenRolesMatrixOffersNoClosedPermission() {

        var closedCodes = closedPermissions().stream().map(Permission::code).toList();

        assertThat(FrontendPermissionCatalog.entries()).extracting(FrontendPermissionCatalog.CatalogEntry::code)
                .doesNotContainAnyElementsOf(closedCodes);
    }

    private static List<Permission> closedPermissions() {

        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(PermissionContribution.class));
        return scanner.findCandidateComponents("dev.axonia").stream()
                .map(candidate -> ClassUtils.resolveClassName(Objects.requireNonNull(candidate.getBeanClassName()),
                        null))
                .filter(type -> ClosedModules.NAMES.contains(type.getPackageName().split("\\.")[2]))
                .map(type -> (PermissionContribution) BeanUtils.instantiateClass(type))
                .flatMap(contribution -> contribution.permissions().stream()).toList();
    }
}
