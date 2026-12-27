package tn.lanci.identity.auth.arch;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.auth.domain.user.profile.Profile;
import tn.lanci.platform.security.permission.PublicEndpoint;
import tn.lanci.platform.security.permission.RequiresPermission;

/** Guards the layers and the deny-by-default rule (architecture v1.3: module boundaries by tests). */
@AnalyzeClasses(packages = "tn.lanci", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  @ArchTest
  static final ArchRule domainHasNoFrameworkOrOuterLayerDependencies = noClasses()
      .that().resideInAPackage("..auth.domain..")
      .should().dependOnClassesThat(resideInAnyPackage("org.springframework..", "jakarta..",
          "com.fasterxml..", "..auth.app..", "..auth.infra..", "..auth.api.."));

  @ArchTest
  static final ArchRule applicationLayerDoesNotKnowInfrastructureOrApi = noClasses()
      .that().resideInAPackage("..auth.app..")
      .should().dependOnClassesThat(resideInAnyPackage("..auth.infra..", "..auth.api.."));

  @ArchTest
  static final ArchRule apiTalksToTheModuleOnlyThroughItsFacades = noClasses()
      .that().resideInAPackage("..auth.api..").and().doNotHaveSimpleName("JwksController")
      .should().dependOnClassesThat().resideInAPackage("..auth.infra..");

  @ArchTest
  static final ArchRule infrastructureDoesNotDependOnTheApi = noClasses()
      .that().resideInAPackage("..auth.infra..")
      .should().dependOnClassesThat().resideInAPackage("..auth.api..");

  @ArchTest
  static final ArchRule everyEndpointDeclaresItsPermissionOrIsExplicitlyPublic = methods()
      .that().arePublic().and().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
      .should().beAnnotatedWith(RequiresPermission.class)
      .orShould().beAnnotatedWith(PublicEndpoint.class)
      .orShould().beAnnotatedWith(PreAuthorize.class);

  @ArchTest
  static final ArchRule verificationDomainHasNoFrameworkOrOuterLayerDependencies = noClasses()
      .that().resideInAPackage("..verification.domain..")
      .should().dependOnClassesThat(resideInAnyPackage("org.springframework..", "jakarta..",
          "com.fasterxml..", "..verification.app..", "..verification.infra..", "..verification.api..",
          "..auth.."));

  @ArchTest
  static final ArchRule verificationApplicationLayerDoesNotKnowInfrastructureOrApi = noClasses()
      .that().resideInAPackage("..verification.app..")
      .should().dependOnClassesThat(resideInAnyPackage("..verification.infra..", "..verification.api.."));

  @ArchTest
  static final ArchRule verificationApiTalksOnlyToItsFacade = noClasses()
      .that().resideInAPackage("..verification.api..")
      .should().dependOnClassesThat().resideInAPackage("..verification.infra..");

  @ArchTest
  static final ArchRule verificationInfrastructureDoesNotDependOnItsApi = noClasses()
      .that().resideInAPackage("..verification.infra..")
      .should().dependOnClassesThat().resideInAPackage("..verification.api..");

  /** The modules share one deployable today, but must stay separable (own database, v1.3 5.4). */
  @ArchTest
  static final ArchRule verificationReachesTheAuthModuleOnlyThroughItsFacade = noClasses()
      .that().resideInAPackage("..verification..")
      .and().doNotHaveSimpleName("AuthAccountDirectory")
      .should().dependOnClassesThat().resideInAPackage("..auth..");

  @ArchTest
  static final ArchRule authNeverDependsOnVerification = noClasses()
      .that().resideInAPackage("..identity.auth..")
      .should().dependOnClassesThat().resideInAPackage("..identity.verification..");

  @ArchTest
  static final ArchRule aProfileIsOnlyCreatedInsideItsUserAggregateOrLoadedFromStorage = noClasses()
      .that().resideInAnyPackage("..auth.app..", "..auth.api..")
      .should().callMethod(Profile.class, "create", UUID.class, String.class, String.class,
          String.class, Instant.class);
}
