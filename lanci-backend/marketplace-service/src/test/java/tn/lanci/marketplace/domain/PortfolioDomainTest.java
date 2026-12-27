package tn.lanci.marketplace.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.portfolio.ImageRules;
import tn.lanci.marketplace.domain.portfolio.Project;

class PortfolioDomainTest {

  private static final UUID STUDENT = UUID.randomUUID();

  private static Project project(String title, String description, String link, List<String> tags) {
    return Project.create(STUDENT, title, description, link, tags, true);
  }

  private static List<String> problems(Runnable action) {
    try {
      action.run();
    } catch (MarketException e) {
      return e.fields().stream().map(f -> f.field() + ":" + f.code()).toList();
    }
    throw new AssertionError("expected the project to be refused");
  }

  @Test
  void aProjectIsTrimmedAndKeepsItsOwnerAndVisibility() {
    Project p = project("  Brand for a café ", " A full identity. ", " https://behance.net/x ", List.of(" logo ", "Print"));
    assertThat(p.title()).isEqualTo("Brand for a café");
    assertThat(p.description()).isEqualTo("A full identity.");
    assertThat(p.link()).isEqualTo("https://behance.net/x");
    assertThat(p.tags()).containsExactly("logo", "Print");
    assertThat(p.studentId()).isEqualTo(STUDENT);
    Project edited = p.withVisibility(false).edit("New", "Text", null, null);
    assertThat(edited.id()).isEqualTo(p.id());
    assertThat(edited.visible()).isFalse();
    assertThat(edited.link()).isNull();
    assertThat(edited.tags()).isEmpty();
  }

  @Test
  void missingOrTooLongTextIsRefusedFieldByField() {
    assertThat(problems(() -> project(" ", null, null, null))).containsExactlyInAnyOrder("title:REQUIRED",
        "description:REQUIRED");
    assertThat(problems(() -> project("t".repeat(121), "d".repeat(2001), null, null)))
        .containsExactlyInAnyOrder("title:TOO_LONG", "description:TOO_LONG");
  }

  @Test
  void aLinkMustBeAWebAddress() {
    assertThat(problems(() -> project("T", "D", "javascript:alert(1)", null))).containsExactly("link:LINK_FORMAT");
    assertThat(problems(() -> project("T", "D", "https://x.tn/" + "a".repeat(200), null)))
        .containsExactly("link:LINK_FORMAT");
    assertThat(project("T", "D", "  ", null).link()).isNull();
  }

  @Test
  void tagsAreDedupedAndLimited() {
    assertThat(project("T", "D", null, List.of("Logo", "logo", "LOGO")).tags()).containsExactly("Logo");
    assertThat(problems(() -> project("T", "D", null, List.of("a", "b", "c", "d", "e", "f"))))
        .containsExactly("tags:TOO_MANY_TAGS");
    for (String bad : new String[] {"", "  ", "a,b", "x".repeat(25)}) {
      assertThat(problems(() -> project("T", "D", null, List.of(bad)))).containsExactly("tags:TAG_FORMAT");
    }
    assertThat(problems(() -> project("T", "D", null, java.util.Arrays.asList("ok", null))))
        .containsExactly("tags:TAG_FORMAT");
    assertThatThrownBy(() -> project("", "", null, null)).extracting(e -> ((MarketException) e).error())
        .isEqualTo(MarketError.VALIDATION_FAILED);
  }

  @Test
  void imageTypeComesFromTheBytesNotTheName() {
    assertThat(ImageRules.typeOf(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0})).isEqualTo("image/jpeg");
    assertThat(ImageRules.typeOf(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0}))
        .isEqualTo("image/png");
    assertThat(ImageRules.typeOf("GIF89a....".getBytes())).isNull();
    assertThat(ImageRules.typeOf("%PDF-1.7".getBytes())).isNull();
    assertThat(ImageRules.typeOf(new byte[0])).isNull();
    assertThat(ImageRules.typeOf(new byte[] {(byte) 0x89, 'P', 'N', 'G'})).isNull();
  }
}
