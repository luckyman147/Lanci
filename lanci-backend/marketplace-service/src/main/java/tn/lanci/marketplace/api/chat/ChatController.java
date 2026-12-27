package tn.lanci.marketplace.api.chat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.marketplace.app.chat.ChatRepository.Message;
import tn.lanci.marketplace.app.chat.ChatRepository.Summary;
import tn.lanci.marketplace.app.chat.ChatService;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** Chat of an accepted application. Lives under /applications so the gateway already routes it. */
@RestController
public class ChatController {

  record SendRequest(String body) {}

  /** {@code mine} tells the screen which side to draw the bubble on. */
  record MessageView(UUID id, UUID senderId, boolean mine, String body, Instant createdAt) {}

  private final ChatService chat;

  ChatController(ChatService chat) {
    this.chat = chat;
  }

  @GetMapping("/api/v1/applications/{id}/messages")
  @RequiresPermission(Permissions.CHAT_OWN_USE)
  public List<MessageView> messages(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @RequestParam(required = false) Instant after) {
    UUID me = UUID.fromString(jwt.getSubject());
    return chat.messages(me, id, after).stream().map(m -> view(m, me)).toList();
  }

  @PostMapping("/api/v1/applications/{id}/messages")
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permissions.CHAT_OWN_USE)
  public MessageView send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody SendRequest r) {
    UUID me = UUID.fromString(jwt.getSubject());
    return view(chat.send(me, id, r.body()), me);
  }

  @PostMapping("/api/v1/applications/{id}/messages/read")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.CHAT_OWN_USE)
  public void read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    chat.markRead(UUID.fromString(jwt.getSubject()), id);
  }

  @GetMapping("/api/v1/applications/conversations")
  @RequiresPermission(Permissions.CHAT_OWN_USE)
  public List<Summary> conversations(@AuthenticationPrincipal Jwt jwt) {
    return chat.conversations(UUID.fromString(jwt.getSubject()));
  }

  @GetMapping("/api/v1/applications/unread")
  @RequiresPermission(Permissions.CHAT_OWN_USE)
  public Map<String, Long> unread(@AuthenticationPrincipal Jwt jwt) {
    return Map.of("count", chat.unread(UUID.fromString(jwt.getSubject())));
  }

  private static MessageView view(Message m, UUID me) {
    return new MessageView(m.id(), m.senderId(), m.senderId().equals(me), m.body(), m.createdAt());
  }
}
