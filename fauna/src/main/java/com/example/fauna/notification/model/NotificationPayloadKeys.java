package com.example.fauna.notification.model;

/** Keys stored in / enriched onto notification payload maps. */
public final class NotificationPayloadKeys {
    public static final String REQUEST_ID = "requestId";
    public static final String MATCH_ID = "matchId";
    public static final String ACTIVITY_ID = "activityId";
    public static final String PET_ID = "petId";
    public static final String REACTION_TYPE = "reactionType";
    public static final String ALREADY_FOLLOWING = "alreadyFollowing";
    public static final String REQUEST_STATUS = "requestStatus";
    public static final String ALREADY_SHARED = "alreadyShared";

    private NotificationPayloadKeys() {
    }
}
