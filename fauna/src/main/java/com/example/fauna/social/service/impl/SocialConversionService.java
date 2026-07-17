package com.example.fauna.social.service;


import com.example.fauna.social.model.entity.Block;
import com.example.fauna.social.model.dto.BlockDTO;
import com.example.fauna.social.model.entity.Follow;
import com.example.fauna.social.model.dto.FollowDTO;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Transactional
public class SocialConversionService implements ISocialConversionService{
    @Override
    public FollowDTO mapToFollowDTO(Follow follow) {
        if (follow == null) return null;

        return FollowDTO.builder()
                .followId(follow.getId())
                .follower(mapToUserDTO(getUser(follow.getFollowerId())))
                .followed(mapToUserDTO(getUser(follow.getFollowedId())))
                .createdAt(follow.getCreatedAt())
                .build();
    }


    @Override
    public BlockDTO mapToBlockDTO(Block block) {
        if (block == null) return null;

        return BlockDTO.builder()
                .blockId(block.getBlockId())
                .blocker(mapToUserDTO(getUser(block.getBlockerId())))
                .blocked(mapToUserDTO(getUser(block.getBlockedId())))
                .createdAt(block.getCreatedAt())
                .build();
    }
}
