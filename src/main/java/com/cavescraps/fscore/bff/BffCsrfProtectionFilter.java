package com.cavescraps.fscore.bff;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class BffCsrfProtectionFilter extends OncePerRequestFilter {

    private final List<String> allowedOrigins;

    public BffCsrfProtectionFilter(
            @Value("${bff.allowed-origins:http://localhost:3000,http://localhost:5173}")
            List<String> allowedOrigins
    ) {
        this.allowedOrigins = List.copyOf(Objects.requireNonNull(allowedOrigins, "allowedOrigins must not be null"));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String origin = request.getHeader("Origin");
        String contextPath = request.getContextPath();
        String path = request.getRequestURI().substring(contextPath.length());
        if (isStateChanging(request.getMethod())
                && path.startsWith("/api/")
                && (!"1".equals(request.getHeader("X-BFF-Request"))
                        || origin == null
                        || !allowedOrigins.contains(origin))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "CSRF validation failed");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean isStateChanging(String method) {
        return HttpMethod.POST.matches(method)
                || HttpMethod.PUT.matches(method)
                || HttpMethod.PATCH.matches(method)
                || HttpMethod.DELETE.matches(method);
    }
}
