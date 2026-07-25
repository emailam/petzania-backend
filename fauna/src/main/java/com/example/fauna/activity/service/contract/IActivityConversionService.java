package com.example.fauna.activity.service.contract;

import com.example.fauna.activity.model.dto.ActivityAuthorDTO;
import com.example.fauna.activity.model.dto.ActivityDTO;
import com.example.fauna.activity.model.dto.ActivityReactorDTO;
import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.entity.ActivityReaction;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.user.model.entity.User;

import java.util.List;
import java.util.Map;

public interface IActivityConversionService {

    ActivityAuthorDTO mapAuthor(User user);

    ActivityDTO mapToActivityDTO(
            Activity activity,
            User author,
            PetDTO subjectPet,
            PetDTO partnerPet,
            User partnerOwner,
            List<PetDTO> siblingPets,
            Map<ActivityReactionType, Long> reactionCounts,
            ActivityReactionType viewerReaction);

    ActivityReactorDTO mapReactor(ActivityReaction reaction, User user, boolean followedByViewer);
}
