package com.example.fauna.social.service.contract;


import com.example.fauna.social.model.entity.Block;
import com.example.fauna.social.model.dto.BlockDTO;
import com.example.fauna.social.model.entity.Follow;
import com.example.fauna.social.model.dto.FollowDTO;

public interface ISocialConversionService {
    FollowDTO mapToFollowDTO(Follow follow);

    BlockDTO mapToBlockDTO(Block block);
}
