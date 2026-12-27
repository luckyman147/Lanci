package tn.lanci.marketplace.arch;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.platform.security.permission.PublicEndpoint;
import tn.lanci.platform.security.permission.RequiresPermission;

/** The layers and the deny-by-default rule, as in identity-service. */
@AnalyzeClasses(packages = "tn.lanci.marketplace", importOptions = ImportOption.DoNotIncludeTests.class)
class MarketArchitectureTest {

  @ArchTest
  static final ArchRule domainIsFreeOfFrameworksAndOuterLayers = noClasses()
      .that().resideInAPackage("..marketplace.domain..")
      .should().dependOnClassesThat(resideInAnyPackage("org.springframework..", "jakarta..", "com.fasterxml..",
          "..marketplace.app..", "..marketplace.infra..", "..marketplace.api.."));

  @ArchTest
  static final ArchRule applicationLayerKnowsNeitherInfrastructureNorApi = noClasses()
      .that().resideInAPackage("..marketplace.app..")
      .should().dependOnClassesThat(resideInAnyPackage("..marketplace.infra..", "..marketplace.api.."));

  @ArchTest
  static final ArchRule apiDoesNotTouchInfrastructure = noClasses()
      .that().resideInAPackage("..marketplace.api..").should().dependOnClassesThat().resideInAPackage("..marketplace.infra..");

  @ArchTest
  static final ArchRule infrastructureDoesNotDependOnTheApi = noClasses()
      .that().resideInAPackage("..marketplace.infra..").should().dependOnClassesThat().resideInAPackage("..marketplace.api..");

  /** Marketplace never reads identity's code or tables: it asks over HTTP. */
  @ArchTest
  static final ArchRule marketplaceDoesNotUseIdentityCode = noClasses()
      .that().resideInAPackage("..marketplace..").should().dependOnClassesThat().resideInAPackage("tn.lanci.identity..");

  @ArchTest
  static final ArchRule everyEndpointDeclaresItsPermissionOrIsExplicitlyPublic = methods()
      .that().arePublic().and().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
      .should().beAnnotatedWith(RequiresPermission.class)
      .orShould().beAnnotatedWith(PublicEndpoint.class)
      .orShould().beAnnotatedWith(PreAuthorize.class);
}
