package com.citafacil.support;

import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Mensajes recibidos. Todas las rutas /api/admin/** exigen el rol ADMIN en SecurityConfig. */
@RestController
@RequestMapping("/api/admin/messages")
public class AdminMessageController {

    public record MessageDTO(Long id, Long userId, String name, String email, String topic, String page,
                             String message, boolean resolved, Instant at, List<ReplyDTO> replies) {

        static MessageDTO from(SupportMessage message, List<SupportReply> replies) {
            return new MessageDTO(message.getId(), message.getUserId(), message.getName(), message.getEmail(),
                    message.getTopic(), message.getPage(), message.getMessage(), message.isResolved(),
                    message.getCreatedAt(),
                    replies.stream().map(reply -> new ReplyDTO(reply.getText(), reply.getCreatedAt())).toList());
        }
    }

    public record ReplyDTO(String text, Instant at) {
    }

    public record ReplyRequest(String text) {
    }

    public record ResolvedRequest(boolean resolved) {
    }

    private final SupportService supportService;

    public AdminMessageController(SupportService supportService) {
        this.supportService = supportService;
    }

    // Los 100 últimos, pendientes o resueltos
    @GetMapping
    public List<MessageDTO> list(@RequestParam(defaultValue = "false") boolean resolved) {
        List<SupportMessage> messages = supportService.list(resolved);
        Map<Long, List<SupportReply>> replies = supportService.repliesTo(messages);
        return messages.stream()
                .map(message -> MessageDTO.from(message, replies.getOrDefault(message.getId(), List.of())))
                .toList();
    }

    @PatchMapping("/{id}/resolved")
    public void setResolved(@PathVariable Long id, @RequestBody ResolvedRequest request) {
        supportService.setResolved(id, request.resolved());
    }

    // Envía la respuesta por correo desde nuestro buzón y da el mensaje por resuelto
    @PostMapping("/{id}/reply")
    public void reply(@PathVariable Long id, @RequestBody ReplyRequest request) {
        supportService.reply(id, request.text());
    }
}
