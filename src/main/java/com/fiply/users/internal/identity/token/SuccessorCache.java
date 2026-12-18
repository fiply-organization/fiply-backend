package com.fiply.users.internal.identity.token;

import com.fiply.shared.LogMasking;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
class SuccessorCache {

    private static final String KEY_PREFIX = "auth:refresh-successor:";
    private static final String KEY_CONTEXT = "fiply-refresh-successor:";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StringRedisTemplate redis;

    void remember(UUID rotatedId, String rotatedRaw, String successorRaw, Duration ttl) {
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            byte[] sealed = cipher(Cipher.ENCRYPT_MODE, rotatedId, rotatedRaw, iv)
                    .doFinal(successorRaw.getBytes(StandardCharsets.UTF_8));
            redis.opsForValue().set(key(rotatedId), encode(iv) + "." + encode(sealed), ttl);
        } catch (Exception e) {
            log.warn("Refresh successor could not be cached, a replay will get a new one: {}", LogMasking.describe(e));
        }
    }

    Optional<String> recall(UUID rotatedId, String rotatedRaw) {
        try {
            String stored = redis.opsForValue().get(key(rotatedId));
            if (stored == null) {
                return Optional.empty();
            }
            String[] parts = stored.split("\\.", 2);
            byte[] iv = Base64.getDecoder().decode(parts[0]);
            byte[] plain = cipher(Cipher.DECRYPT_MODE, rotatedId, rotatedRaw, iv)
                    .doFinal(Base64.getDecoder().decode(parts[1]));
            return Optional.of(new String(plain, StandardCharsets.UTF_8));
        } catch (Exception e) {
            log.warn("Cached refresh successor could not be read, a replay will get a new one: {}",
                    LogMasking.describe(e));
            return Optional.empty();
        }
    }

    private static Cipher cipher(int mode, UUID rotatedId, String rotatedRaw, byte[] iv) throws Exception {
        byte[] key = MessageDigest.getInstance("SHA-256")
                .digest((KEY_CONTEXT + rotatedRaw).getBytes(StandardCharsets.UTF_8));
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(rotatedId.toString().getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private static String encode(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static String key(UUID rotatedId) {
        return KEY_PREFIX + rotatedId;
    }
}
