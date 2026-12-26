package com.citafacil.support;

import java.util.stream.Collectors;
import java.util.Map;
import java.util.List;
import java.time.Instant;
import java.time.Duration;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.mail.MailException;
import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import com.citafacil.entity.user.User;
import com.citafacil.security.LoginAttemptService;
import com.citafacil.service.EmailService;
import com.citafacil.service.UserService;
import com.citafacil.support.SupportController.SupportRequest;
import org.springframework.stereotype.Service;

@Service
public class SupportService {

    private static final Logger log = LoggerFactory.getLogger(SupportService.class);
    // Lo dice la página de privacidad: si cambia aquí, hay que cambiarlo allí
    private static final Duration KEEP = Duration.ofDays(365);
    private static final int MIN_LENGTH = 10;
    private static final int MAX_LENGTH = 2000;
    private static final int MAX_REPLY = 4000;
    private static final int MAX_LABEL = 80;
    private static final String REPORT_TOPIC = "Aviso de contenido ilegal o falso";

    private final UserService userService;
    private final EmailService emailService;
    private final SupportMessageRepository messages;
    private final SupportReplyRepository replies;
    private final LoginAttemptService loginAttemptService;

    public SupportService(
            UserService userService,
            EmailService emailService,
            SupportMessageRepository messages,
            SupportReplyRepository replies,
            LoginAttemptService loginAttemptService) {
        this.userService = userService;
        this.emailService = emailService;
        this.messages = messages;
        this.replies = replies;
        this.loginAttemptService = loginAttemptService;
    }

    public void send(Long userId, SupportRequest request, String address) {
        String text = request.message() == null ? "" : request.message().strip();
        if (text.length() < MIN_LENGTH) {
            throw new IllegalArgumentException("Cuéntanos un poco más para poder ayudarte");
        }
        if (text.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("El mensaje es demasiado largo");
        }

        String name;
        String who;
        String replyTo;
        if (userId == null) {
            replyTo = userService.cleanEmail(request.email());
            // Cualquiera puede escribir el correo de otra persona
            name = label(request.name()).isEmpty() ? "Sin nombre" : label(request.name());
            who = name + ", sin iniciar sesión. El correo no está comprobado";
        } else {
            User user = userService.findUser(userId);
            replyTo = user.getEmail();
            name = user.getName() == null ? replyTo : user.getName();
            who = "%s (usuario %d, %s)".formatted(name, user.getId(), user.getRole());
        }

        loginAttemptService.registerSupport(address);
        // El chat no lo envía
        boolean report = Boolean.TRUE.equals(request.report());
        String topic = report ? REPORT_TOPIC : label(request.topic());
        String page = label(request.page());
        messages.save(new SupportMessage(userId, name, replyTo, topic, page, text));

        // Ya está guardado y se ve en Administración: si el correo falla, el mensaje no se pierde
        try {
            emailService.sendSupport(replyTo, who, topic, page, text);
            if (report && loginAttemptService.allowReceipt(replyTo)) {
                emailService.sendReportReceived(replyTo);
            }
        } catch (MailException e) {
            log.error("No se ha podido enviar por correo un mensaje de contacto", e);
        }
    }

    public List<SupportMessage> list(boolean resolved) {
        return messages.findTop100ByResolvedOrderByIdDesc(resolved);
    }

    @Transactional
    public void setResolved(Long id, boolean resolved) {
        find(id).setResolved(resolved);
    }

    // Primero se envía y luego se guarda: si el correo falla, no queda como respondido
    public void reply(Long id, String text) {
        String clean = text == null ? "" : text.strip();
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("Escribe la respuesta");
        }
        if (clean.length() > MAX_REPLY) {
            throw new IllegalArgumentException("La respuesta es demasiado larga");
        }

        SupportMessage message = find(id);
        emailService.sendSupportReply(message.getEmail(), message.getTopic(), message.getMessage(), clean);
        replies.save(new SupportReply(id, clean));
        message.setResolved(true);
        messages.save(message);
    }

    public Map<Long, List<SupportReply>> repliesTo(List<SupportMessage> list) {
        return replies.findByMessageIdInOrderById(list.stream().map(SupportMessage::getId).toList()).stream()
                .collect(Collectors.groupingBy(SupportReply::getMessageId));
    }

    private SupportMessage find(Long id) {
        return messages.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Mensaje no encontrado"));
    }

    @Transactional
    @Scheduled(initialDelayString = "PT10M", fixedDelayString = "PT24H")
    public void deleteOld() {
        messages.deleteOlderThan(Instant.now().minus(KEEP));
    }

    // Textos cortos que acompañan al mensaje
    private String label(String value) {
        String clean = value == null ? "" : value.strip();
        return clean.substring(0, Math.min(clean.length(), MAX_LABEL));
    }
}
