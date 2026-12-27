package tn.lanci.marketplace.it.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** PF-01: images of a project: real type, limits, cleaned metadata, public random address. */
class PortfolioImagesIT extends MarketTestBase {

  static final String P = "/api/v1/portfolio/projects";

  static byte[] picture(String format) throws Exception {
    BufferedImage image = new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, format, out);
    return out.toByteArray();
  }

  /** A JPEG that also carries a comment segment, standing in for hidden metadata such as a GPS position. */
  static byte[] jpegWithSecret(String secret) throws Exception {
    byte[] jpeg = picture("jpg");
    byte[] text = secret.getBytes(StandardCharsets.US_ASCII);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(jpeg, 0, 2);
    out.write(new byte[] {(byte) 0xFF, (byte) 0xFE, 0, (byte) (text.length + 2)});
    out.write(text);
    out.write(jpeg, 2, jpeg.length - 2);
    return out.toByteArray();
  }

  String newProject(Person me) throws Exception {
    return json(call("POST", P, me, Map.of("title", "T", "description", "D"))).get("id").asText();
  }

  ResultActions upload(Person me, String projectId, byte[] bytes, String name) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.multipart(P + "/" + projectId + "/images")
        .file(new MockMultipartFile("file", name, "image/jpeg", bytes))
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + me.token()));
  }

  @Test
  void anImageIsStoredCleanedAndServedByItsRandomAddress() throws Exception {
    Person me = student();
    String project = newProject(me);
    JsonNode image = json(upload(me, project, jpegWithSecret("GPS-36.8N-10.1E"), "photo.jpg")
        .andExpect(status().isCreated()));
    String url = image.get("url").asText();
    assertThat(url).startsWith("/api/v1/portfolio/images/");

    byte[] served = mvc.perform(MockMvcRequestBuilders.get(url)).andExpect(status().isOk())
        .andReturn().getResponse().getContentAsByteArray();
    assertThat(new String(served, StandardCharsets.ISO_8859_1)).doesNotContain("GPS-36.8N");
    assertThat(ImageIO.read(new java.io.ByteArrayInputStream(served)).getWidth()).isEqualTo(40);
    mvc.perform(MockMvcRequestBuilders.get(url)).andExpect(
        org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Type", "image/jpeg"));

    assertThat(json(call("GET", P, me, null)).get(0).get("images").get(0).get("url").asText()).isEqualTo(url);
    mvc.perform(MockMvcRequestBuilders.get("/api/v1/portfolio/images/" + UUID.randomUUID()))
        .andExpect(status().isNotFound());
  }

  @Test
  void pngIsAcceptedAndWhatIsNotAPictureIsRefusedWhateverItsName() throws Exception {
    Person me = student();
    String project = newProject(me);
    upload(me, project, picture("png"), "a.png").andExpect(status().isCreated());
    for (byte[] bad : new byte[][] {"<?php echo 1;".getBytes(), "GIF89a".getBytes(), new byte[0]}) {
      upload(me, project, bad, "evil.jpg").andExpect(status().isUnprocessableEntity())
          .andExpect(jsonPath("$.errors[0].field").value("file"));
    }
    byte[] truncated = picture("png");
    upload(me, project, java.util.Arrays.copyOf(truncated, 20), "cut.png").andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("FILE_TYPE"));
  }

  @Test
  void codeHiddenAfterAPictureIsRefused() throws Exception {
    Person me = student();
    String project = newProject(me);
    byte[] jpeg = picture("jpg");
    byte[] tail = "<script>alert(1)</script>".getBytes(StandardCharsets.US_ASCII);
    byte[] polyglot = new byte[jpeg.length + tail.length];
    System.arraycopy(jpeg, 0, polyglot, 0, jpeg.length);
    System.arraycopy(tail, 0, polyglot, jpeg.length, tail.length);

    upload(me, project, polyglot, "photo.jpg").andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("FILE_SUSPICIOUS"));
  }

  @Test
  void aLargePictureIsStoredScaledDownToAtMost1600Pixels() throws Exception {
    Person me = student();
    String project = newProject(me);
    BufferedImage big = new BufferedImage(3200, 2400, BufferedImage.TYPE_INT_RGB);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(big, "jpg", out);

    JsonNode image = json(upload(me, project, out.toByteArray(), "big.jpg").andExpect(status().isCreated()));
    byte[] stored = mvc.perform(MockMvcRequestBuilders.get(image.get("url").asText())).andReturn().getResponse()
        .getContentAsByteArray();
    BufferedImage back = ImageIO.read(new java.io.ByteArrayInputStream(stored));
    assertThat(Math.max(back.getWidth(), back.getHeight())).isEqualTo(1600);
  }

  @Test
  void upToSixImagesOfFiveMegabytes() throws Exception {
    Person me = student();
    String project = newProject(me);
    for (int i = 0; i < 6; i++) {
      upload(me, project, picture("png"), "p" + i + ".png").andExpect(status().isCreated());
    }
    upload(me, project, picture("png"), "7.png").andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("TOO_MANY_IMAGES"));
    String other = newProject(me);
    upload(me, other, new byte[5 * 1024 * 1024 + 1], "big.jpg").andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("FILE_TOO_LARGE"));
    upload(me, other, new byte[7 * 1024 * 1024], "huge.jpg").andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("FILE_TOO_LARGE"));
  }

  @Test
  void missingFileAndWrongOwnerAreRefused() throws Exception {
    Person me = student();
    String project = newProject(me);
    mvc.perform(MockMvcRequestBuilders.multipart(P + "/" + project + "/images")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + me.token()))
        .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errors[0].code").value("FILE_REQUIRED"));
    upload(student(), project, picture("png"), "a.png").andExpect(status().isNotFound());
    upload(business(), project, picture("png"), "a.png").andExpect(status().isForbidden());
  }

  @Test
  void removingAnImageOrAProjectRemovesTheFile() throws Exception {
    Person me = student();
    String project = newProject(me);
    String first = json(upload(me, project, picture("png"), "a.png")).get("url").asText();
    String second = json(upload(me, project, picture("png"), "b.png")).get("url").asText();
    String firstId = first.substring(first.lastIndexOf('/') + 1);

    call("DELETE", P + "/" + project + "/images/" + UUID.randomUUID(), me, null).andExpect(status().isNotFound());
    call("DELETE", P + "/" + project + "/images/" + firstId, student(), null).andExpect(status().isNotFound());
    call("DELETE", P + "/" + project + "/images/" + firstId, me, null).andExpect(status().isNoContent());
    mvc.perform(MockMvcRequestBuilders.get(first)).andExpect(status().isNotFound());
    mvc.perform(MockMvcRequestBuilders.get(second)).andExpect(status().isOk());

    call("DELETE", P + "/" + project, me, null).andExpect(status().isNoContent());
    mvc.perform(MockMvcRequestBuilders.get(second)).andExpect(status().isNotFound());
  }
}
