package com.example.nodus.config;

import com.example.nodus.entity.User;
import com.example.nodus.exception.UnauthorizedException;
import com.example.nodus.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String ATTR_CURRENT_USER = "currentUser";
    public static final String ATTR_CURRENT_TOKEN = "currentToken";

    private final AuthService authService;

    public AuthInterceptor(AuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"OPTIONS".equalsIgnoreCase(request.getMethod())) {
            String authHeader = request.getHeader("Authorization");
            if (authHeader == null || authHeader.isBlank()) {
                throw new UnauthorizedException("Silakan login terlebih dahulu dan masukkan Bearer token pada tombol Authorize");
            }

            String token = extractBearerToken(authHeader);
            User user = authService.authenticate(token);
            request.setAttribute(ATTR_CURRENT_USER, authService.toUserProfile(user));
            request.setAttribute(ATTR_CURRENT_TOKEN, token);
        }
        return true;
    }

    private String extractBearerToken(String header) {
        String trimmed = header.trim();
        if (trimmed.length() > 7 && trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return trimmed.substring(7).trim();
        }
        return trimmed;
    }
}
