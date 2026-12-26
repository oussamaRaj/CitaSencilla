package com.citafacil.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Rechaza los envíos enormes antes de leerlos. Lo más largo que manda la web es el horario de una semana.
 * Los que no dicen su tamaño también se rechazan: el navegador siempre lo dice.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestSizeFilter extends OncePerRequestFilter {

    private static final long MAX_BYTES = 256 * 1024;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean unknownSize = request.getContentLengthLong() < 0 && request.getHeader("Transfer-Encoding") != null;

        if (unknownSize || request.getContentLengthLong() > MAX_BYTES) {
            response.setStatus(unknownSize
                    ? HttpServletResponse.SC_LENGTH_REQUIRED : HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            response.setHeader("Connection", "close");
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"message\": \"Los datos enviados son demasiado grandes\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
