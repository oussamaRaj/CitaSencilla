package com.citafacil.notice;

import com.citafacil.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Envía el correo cuando la decisión ya está guardada. */
@Component
public class DecisionNotifier {

    private static final Logger log = LoggerFactory.getLogger(DecisionNotifier.class);

    private final EmailService emailService;

    public DecisionNotifier(EmailService emailService) {
        this.emailService = emailService;
    }

    @TransactionalEventListener
    void send(DecisionNotice notice) {
        Thread.startVirtualThread(() -> {
            try {
                emailService.sendDecision(notice);
            } catch (RuntimeException e) {
                log.error("No se ha podido enviar el aviso de una decisión ({})", notice.kind(), e);
            }
        });
    }
}
