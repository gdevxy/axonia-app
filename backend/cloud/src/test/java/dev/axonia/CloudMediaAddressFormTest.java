package dev.axonia;

import java.util.Set;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.PackageMatchers;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

import dev.axonia.media.api.AbsoluteMediaLinks;
import dev.axonia.media.api.MediaLinks;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * {@code MediaAddressFormTest} for the Cloud, whose own mail senders and broker are read outside the application's
 * pages too. The public Hub and invite pages are the application's own, so {@code dev.axonia.hub} takes the path form.
 */
class CloudMediaAddressFormTest {

    private static final String[] READ_OUTSIDE_THE_PAGES = {"dev.axonia.roundup..", "dev.axonia.communication..",
            "dev.axonia.agent..", "dev.axonia.privacy..", "dev.axonia.events..", "dev.axonia.support..",
            "dev.axonia.ring..", "dev.axonia.retired..", "dev.axonia.broker.."};

    /** Production classes only: core's test-jar is on this classpath, and its classes are not in any test-classes. */
    private static final ImportOption PRODUCTION_CODE = location -> new ImportOption.DoNotIncludeTests()
            .includes(location) && !location.contains("-tests.jar");

    private static final Set<String> ADDRESS_ACCESSORS = Set.of("avatarUrl", "badgeUrl", "heroUrl", "imageUrl");

    private static final JavaClasses PRODUCTION = new ClassFileImporter().withImportOption(PRODUCTION_CODE)
            .importPackages("dev.axonia");

    @Test
    void whatIsReadOutsideTheApplicationsPagesNeverTakesThePathForm() {

        // then
        noClasses().that().resideInAnyPackage(READ_OUTSIDE_THE_PAGES).should().dependOnClassesThat()
                .areAssignableTo(MediaLinks.class).check(PRODUCTION);
    }

    @Test
    void onlyWhatIsReadOutsideThePagesTakesTheAbsoluteForm() {

        // then
        noClasses().that().resideOutsideOfPackages(READ_OUTSIDE_THE_PAGES).and()
                .resideOutsideOfPackage("dev.axonia.media..").should().dependOnClassesThat()
                .areAssignableTo(AbsoluteMediaLinks.class).check(PRODUCTION);
    }

    @Test
    void whatIsReadOutsideTheApplicationsPagesNeverReadsAnAddressMintedForThePages() {

        // then
        noClasses().that().resideInAnyPackage(READ_OUTSIDE_THE_PAGES).should()
                .callMethodWhere(readsAnAddressMintedForThePages()).check(PRODUCTION);
    }

    private static DescribedPredicate<JavaMethodCall> readsAnAddressMintedForThePages() {

        var outsideThePages = PackageMatchers.of(READ_OUTSIDE_THE_PAGES);
        return DescribedPredicate.describe("an image address of a class the application's pages read",
                call -> ADDRESS_ACCESSORS.contains(call.getName())
                        && !outsideThePages.test(call.getTargetOwner().getPackageName()));
    }
}
