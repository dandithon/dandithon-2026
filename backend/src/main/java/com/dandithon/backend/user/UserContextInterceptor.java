package com.dandithon.backend.user;

import com.dandithon.backend.common.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.TransientDataAccessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class UserContextInterceptor implements HandlerInterceptor {

    private final GuestCredentialService credentials;

    public UserContextInterceptor(GuestCredentialService credentials) {
        this.credentials = credentials;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String header = request.getHeader("X-User-Id");
        if (header == null || header.isBlank()) {
            header = request.getHeader("X-Guest-Id");
        }

        long userId = 1L;
        if (header != null && !header.isBlank()) {
            try {
                userId = Long.parseLong(header.trim());
            } catch (NumberFormatException invalid) {
                throw ApiException.invalid("게스트 ID를 확인해 주세요.");
            }
            if (userId < 1 || userId > 1_000_000_000_000L) {
                throw ApiException.invalid("게스트 ID를 확인해 주세요.");
            }
        }
        // ID 1 is the shared public presentation demo. Personal guest IDs require a credential.
        if (userId != 1L) {
            String token = request.getHeader("X-Guest-Token");
            try {
                credentials.verifyOrEnroll(userId, token);
            } catch (DataIntegrityViolationException | TransientDataAccessException concurrentEnrollment) {
                // A concurrent first request may have inserted this ID. Retry in a fresh transaction.
                credentials.verifyOrEnroll(userId, token);
            }
        }

        UserContext.setUserId(userId);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }
}
