package com.example.fauna.activity.service.impl;

import com.example.fauna.activity.model.dto.ActivityAuthorDTO;
import com.example.fauna.activity.model.dto.ActivityDTO;
import com.example.fauna.activity.model.dto.ActivityReactorDTO;
import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.entity.ActivityReaction;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.service.contract.IActivityConversionService;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.user.model.entity.User;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@AllArgsConstructor
public class ActivityConversionService implements IActivityConversionService {

    private final MediaService mediaService;

    @Override
    public ActivityAuthorDTO mapAuthor(User user) {
        if (user == null) {
            return null;
        }
        return ActivityAuthorDTO.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .profilePictureURL(mediaService.resolveUrl(user.getProfilePictureMediaId()))
                .build();
    }

    @Override
    public ActivityDTO mapToActivityDTO(
            Activity activity,
            User author,
            PetDTO subjectPet,
            PetDTO partnerPet,
            User partnerOwner,
            List<PetDTO> siblingPets,
            Map<ActivityReactionType, Long> reactionCounts,
            ActivityReactionType viewerReaction) {
        return ActivityDTO.builder()
                .activityId(activity.getId())
                .type(activity.getType())
                .author(mapAuthor(author))
                .subjectPet(subjectPet)
                .partnerPet(partnerPet)
                .partnerOwner(mapAuthor(partnerOwner))
                .siblingPets(siblingPets)
                .reactionCounts(reactionCounts)
                .viewerReaction(viewerReaction)
                .createdAt(activity.getCreatedAt())
                .build();
    }

    @Override
    public ActivityReactorDTO mapReactor(ActivityReaction reaction, User user, boolean followedByViewer) {
        return ActivityReactorDTO.builder()
                .userId(reaction.getUserId())
                .username(user != null ? user.getUsername() : null)
                .profilePictureURL(user != null ? mediaService.resolveUrl(user.getProfilePictureMediaId()) : null)
                .reactionType(reaction.getReactionType())
                .createdAt(reaction.getCreatedAt())
                .followedByViewer(followedByViewer)
                .build();
    }
}
