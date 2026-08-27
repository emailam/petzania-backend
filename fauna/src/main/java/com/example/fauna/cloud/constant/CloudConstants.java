package com.example.fauna.cloud.constant;

import java.time.Duration;

public final class CloudConstants {
    private CloudConstants() {
    }
    // Media
    public static final int MAX_PET_GALLERY_IMAGES = 5;
    public static final int MAX_VACCINE_RECORDS = 3;
    public static final int MAX_CHAT_ATTACHMENTS = 1;
    public static final int MAX_PROFILE_PICTURES = 1;
    public static final Duration CHAT_ATTACHMENT_PRESIGNED_URL_TTL = Duration.ofMinutes(5);
}
