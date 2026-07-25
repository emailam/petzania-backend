package com.example.fauna.social.service.impl;


import com.example.fauna.social.model.entity.Block;
import com.example.fauna.social.model.dto.BlockDTO;
import com.example.fauna.social.model.entity.Follow;
import com.example.fauna.social.model.dto.FollowDTO;
import com.example.fauna.social.service.contract.ISocialConversionService;
import com.example.fauna.user.service.contract.IUserConversionService;
import com.example.fauna.user.service.contract.IUserService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Transactional
public class SocialConversionService implements ISocialConversionService {
    private final IUserConversionService userConversionService;
    private final IUserService userService;
    @Override
    public FollowDTO mapToFollowDTO(Follow follow) {
        if (follow == null) return null;

        return FollowDTO.builder()
                .followId(follow.getId())
                .follower(userConversionService.mapToUserDTO(userService.getUser(follow.getFollowerId())))
                .followed(userConversionService.mapToUserDTO(userService.getUser(follow.getFollowedId())))
                .createdAt(follow.getCreatedAt())
                .build();
    }


    @Override
    public BlockDTO mapToBlockDTO(Block block) {
        if (block == null) return null;

        return BlockDTO.builder()
                .blockId(block.getBlockId())
                .blocker(userConversionService.mapToUserDTO(userService.getUser(block.getBlockerId())))
                .blocked(userConversionService.mapToUserDTO(userService.getUser(block.getBlockedId())))
                .createdAt(block.getCreatedAt())
                .build();
    }
}
