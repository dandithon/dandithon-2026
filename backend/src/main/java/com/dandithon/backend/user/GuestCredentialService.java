package com.dandithon.backend.user;

import com.dandithon.backend.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GuestCredentialService {
    private final UserRepository users;
    private final EntityManager entityManager;

    public GuestCredentialService(UserRepository users, EntityManager entityManager) {
        this.users = users;
        this.entityManager = entityManager;
    }

    public static boolean validToken(String token) {
        return token != null && token.matches("[a-f0-9]{64}");
    }

    @Transactional
    public void verifyOrEnroll(long userId, String token) {
        if (!validToken(token)) {
            throw new ApiException("GUEST_CREDENTIAL_REQUIRED", "게스트 인증 정보를 확인해 주세요.", HttpStatus.UNAUTHORIZED);
        }
        String hash = hash(token);
        var existing = users.findForUpdate(userId);
        if (existing.isEmpty()) {
            var user = new GuestUser(userId);
            user.bindCredentialHash(hash);
            entityManager.persist(user);
            users.flush();
            return;
        }
        var user = existing.get();
        if (user.credentialHash() == null) {
            // A legacy browser has only its original guest ID. Bind it once while holding the row lock.
            user.bindCredentialHash(hash);
            return;
        }
        if (!MessageDigest.isEqual(user.credentialHash().getBytes(StandardCharsets.US_ASCII),
                hash.getBytes(StandardCharsets.US_ASCII))) {
            throw new ApiException("GUEST_CREDENTIAL_INVALID", "게스트 인증 정보를 확인해 주세요.", HttpStatus.UNAUTHORIZED);
        }
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }
}
