package com.example.fauna.activity.service.contract;

import com.example.fauna.activity.model.dto.ActivityDTO;
import com.example.fauna.activity.model.dto.ActivityReactorDTO;
import com.example.fauna.activity.model.dto.ShareActivityDTO;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface IActivityService {

    ActivityDTO share(UUID authorId, ShareActivityDTO dto);

    void delete(UUID authorId, UUID activityId);

    Page<ActivityDTO> getFeed(UUID viewerId, int page, int size);

    Page<ActivityDTO> getMyActivities(UUID userId, int page, int size);

    ActivityDTO react(UUID userId, UUID activityId, ActivityReactionType reactionType);

    void removeReaction(UUID userId, UUID activityId);

    Page<ActivityReactorDTO> getReactors(UUID viewerId, UUID activityId, int page, int size);
}
