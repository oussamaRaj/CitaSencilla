package com.citafacil.admin;

import com.citafacil.security.BusinessAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;

/**
 * Apunta cada cambio que hace un administrador, venga de la pantalla que venga.
 * Está en un solo sitio para que ninguna operación nueva se quede sin apuntar.
 */
@Component
public class AdminActionInterceptor implements HandlerInterceptor {

    public static final String DETAIL = "admin.detail";

    private static final Logger log = LoggerFactory.getLogger(AdminActionInterceptor.class);

    private final AdminActionRepository actions;
    private final BusinessAccess access;

    public AdminActionInterceptor(AdminActionRepository actions, BusinessAccess access) {
        this.actions = actions;
        this.access = access;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        String path = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (path == null || "GET".equals(request.getMethod()) || response.getStatus() >= 400
                || path.startsWith("/api/auth") || path.startsWith("/api/support") || !access.isAdmin()) {
            return;
        }

        AdminTarget type = typeOf(path);
        Long id = idOf(request);
        // Los cambios en su propia cuenta no son administración
        if (path.startsWith("/api/users") && access.currentUserId().equals(id)) {
            return;
        }

        try {
            actions.save(new AdminAction(access.currentUserId(),
                    request.getMethod() + " " + path.substring("/api".length()),
                    id == null ? null : type, id, (String) request.getAttribute(DETAIL)));
        } catch (RuntimeException e) {
            // El cambio ya está hecho: que no falle por no poder apuntarlo
            log.error("No se ha podido apuntar una acción del administrador", e);
        }
    }

    private AdminTarget typeOf(String path) {
        if (path.contains("business")) {
            return AdminTarget.BUSINESS;
        }
        if (path.contains("users")) {
            return AdminTarget.USER;
        }
        if (path.contains("appointments")) {
            return AdminTarget.APPOINTMENT;
        }
        if (path.contains("offered-services")) {
            return AdminTarget.SERVICE;
        }
        return path.contains("professionals") ? AdminTarget.PROFESSIONAL : null;
    }

    private Long idOf(HttpServletRequest request) {
        Object variables = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (!(variables instanceof Map<?, ?> map) || map.isEmpty()) {
            return null;
        }
        return Long.valueOf(map.values().iterator().next().toString());
    }
}
