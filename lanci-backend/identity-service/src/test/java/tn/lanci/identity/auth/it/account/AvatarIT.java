package tn.lanci.identity.auth.it.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;

/** The profile picture: only real small images, a public random address, and it follows the person everywhere. */
class AvatarIT extends IntegrationTestBase {

  /** A real picture with a transparent corner, so it stays a PNG; and a real photo-like JPEG. */
  private static final byte[] PNG = picture(64, 64, BufferedImage.TYPE_INT_ARGB, "png");
  private static final byte[] JPEG = picture(64, 64, BufferedImage.TYPE_INT_RGB, "jpg");

  private static byte[] picture(int w, int h, int type, String format) {
    try {
      BufferedImage image = new BufferedImage(w, h, type);
      Graphics2D g = image.createGraphics();
      g.setColor(Color.ORANGE);
      g.fillOval(8, 8, w - 16, h - 16);
      g.dispose();
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(image, format, out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private ResultActions upload(String token, byte[] bytes) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/auth/me/avatar")
        .file(new MockMultipartFile("file", "me.png", "image/png", bytes))
        .with(r -> {
          r.setMethod("PUT");
          return r;
        })
        .header("X-LANCI-App", "web").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  @Test
  void aPersonSetsAPictureAndItIsServedAtItsPublicAddress() throws Exception {
    String token = sessions.accessToken(sessions.createUser(Role.STUDENT), "web");

    JsonNode user = sessions.json(upload(token, PNG).andExpect(status().isOk())
        .andExpect(jsonPath("$.profile.avatarUrl").isNotEmpty()));
    String url = user.at("/profile/avatarUrl").asText();
    assertThat(url).startsWith("/api/v1/auth/avatars/");

    var response = mvc.perform(MockMvcRequestBuilders.get(url)).andExpect(status().isOk())
        .andExpect(header().string("Content-Type", "image/png"))
        .andExpect(header().string("X-Content-Type-Options", "nosniff")).andReturn().getResponse();
    assertThat(ImageIO.read(new ByteArrayInputStream(response.getContentAsByteArray()))).isNotNull();
    sessions.get("/api/v1/auth/me", token).andExpect(jsonPath("$.profile.avatarUrl").value(url));
  }

  @Test
  void aNewPictureGetsANewAddressAndTheOldOneIsGone() throws Exception {
    String token = sessions.accessToken(sessions.createUser(Role.BUSINESS), "web");
    String first = sessions.json(upload(token, PNG)).at("/profile/avatarUrl").asText();
    String second = sessions.json(upload(token, JPEG)).at("/profile/avatarUrl").asText();

    assertThat(second).isNotEqualTo(first);
    mvc.perform(MockMvcRequestBuilders.get(first)).andExpect(status().isNotFound());
    mvc.perform(MockMvcRequestBuilders.get(second)).andExpect(status().isOk())
        .andExpect(header().string("Content-Type", "image/jpeg"));
  }

  @Test
  void onlyRealSmallImagesAreKept() throws Exception {
    String token = sessions.accessToken(sessions.createUser(Role.STUDENT), "web");

    upload(token, "<svg onload=alert(1)>".getBytes()).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("FILE_TYPE"));
    upload(token, new byte[0]).andExpect(status().isUnprocessableEntity());
    byte[] big = new byte[512 * 1024 + 1];
    System.arraycopy(PNG, 0, big, 0, 8);
    upload(token, big).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("FILE_TOO_LARGE"));
    sessions.get("/api/v1/auth/me", token).andExpect(jsonPath("$.profile.avatarUrl").doesNotExist());
  }

  @Test
  void codeHiddenBehindARealPictureIsRefused() throws Exception {
    String token = sessions.accessToken(sessions.createUser(Role.STUDENT), "web");
    byte[] tail = "<?php system($_GET['c']); ?>".getBytes();
    byte[] polyglot = new byte[JPEG.length + tail.length];
    System.arraycopy(JPEG, 0, polyglot, 0, JPEG.length);
    System.arraycopy(tail, 0, polyglot, JPEG.length, tail.length);

    upload(token, polyglot).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("FILE_SUSPICIOUS"));
    sessions.get("/api/v1/auth/me", token).andExpect(jsonPath("$.profile.avatarUrl").doesNotExist());
  }

  @Test
  void aLargePictureIsStoredSmallerThan512Pixels() throws Exception {
    String token = sessions.accessToken(sessions.createUser(Role.STUDENT), "web");
    byte[] large = picture(1400, 1000, BufferedImage.TYPE_INT_RGB, "jpg");
    org.junit.jupiter.api.Assumptions.assumeTrue(large.length <= 512 * 1024);

    String url = sessions.json(upload(token, large).andExpect(status().isOk())).at("/profile/avatarUrl").asText();
    var stored = mvc.perform(MockMvcRequestBuilders.get(url)).andReturn().getResponse().getContentAsByteArray();
    BufferedImage image = ImageIO.read(new ByteArrayInputStream(stored));
    assertThat(Math.max(image.getWidth(), image.getHeight())).isEqualTo(512);
  }

  @Test
  void thePictureCanBeRemoved() throws Exception {
    String token = sessions.accessToken(sessions.createUser(Role.STUDENT), "web");
    String url = sessions.json(upload(token, PNG)).at("/profile/avatarUrl").asText();

    mvc.perform(MockMvcRequestBuilders.delete("/api/v1/auth/me/avatar").header("X-LANCI-App", "web")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk()).andExpect(jsonPath("$.profile.avatarUrl").doesNotExist());
    mvc.perform(MockMvcRequestBuilders.get(url)).andExpect(status().isNotFound());
  }

  @Test
  void aPictureNeedsASession() throws Exception {
    mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/auth/me/avatar")
            .file(new MockMultipartFile("file", "me.png", "image/png", PNG)).with(r -> {
              r.setMethod("PUT");
              return r;
            }))
        .andExpect(status().isUnauthorized());
  }
}
