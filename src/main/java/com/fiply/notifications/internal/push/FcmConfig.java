package com.fiply.notifications.internal.push;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

@Configuration
@ConditionalOnExpression("!'${fcm.credentials-path:}'.isEmpty() or !'${fcm.credentials-base64:}'.isEmpty()")
@Slf4j
class FcmConfig {

    private static final String APP_NAME = "fiply-fcm";
    private static final int CONNECT_TIMEOUT_MILLIS = 5_000;
    private static final int READ_TIMEOUT_MILLIS = 10_000;
    private static final int WRITE_TIMEOUT_MILLIS = 10_000;

    @Bean
    FirebaseMessaging firebaseMessaging(@Value("${fcm.credentials-path:}") String credentialsPath,
                                        @Value("${fcm.credentials-base64:}") String credentialsBase64) throws IOException {
        try (InputStream credentials = openCredentials(credentialsPath, credentialsBase64)) {
            GoogleCredentials googleCredentials = GoogleCredentials.fromStream(credentials);
            FirebaseOptions.Builder builder = FirebaseOptions.builder()
                    .setCredentials(googleCredentials)
                    .setConnectTimeout(CONNECT_TIMEOUT_MILLIS)
                    .setReadTimeout(READ_TIMEOUT_MILLIS)
                    .setWriteTimeout(WRITE_TIMEOUT_MILLIS);
            if (googleCredentials instanceof ServiceAccountCredentials serviceAccount) {
                builder.setProjectId(serviceAccount.getProjectId());
            }
            FirebaseOptions options = builder.build();
            FirebaseApp app = FirebaseApp.getApps().stream()
                    .filter(existing -> APP_NAME.equals(existing.getName()))
                    .findFirst()
                    .orElseGet(() -> FirebaseApp.initializeApp(options, APP_NAME));
            log.info("Firebase messaging initialised for project {}", app.getOptions().getProjectId());
            return FirebaseMessaging.getInstance(app);
        }
    }

    private static InputStream openCredentials(String credentialsPath, String credentialsBase64) throws IOException {
        if (!credentialsPath.isEmpty()) {
            return Files.newInputStream(Path.of(credentialsPath));
        }
        return new ByteArrayInputStream(Base64.getDecoder().decode(credentialsBase64.getBytes(StandardCharsets.UTF_8)));
    }
}
