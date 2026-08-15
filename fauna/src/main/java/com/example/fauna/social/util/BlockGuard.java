package com.example.fauna.social.util;

import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.social.repository.BlockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class BlockGuard {

    private final BlockRepository blockRepository;

    private boolean isBlockedEitherWay(UUID userA, UUID userB) {
        if (userA == null || userB == null || userA.equals(userB)) {
            return false;
        }
        return blockRepository.existsByBlockerIdAndBlockedId(userA, userB)
                || blockRepository.existsByBlockerIdAndBlockedId(userB, userA);
    }

    public void assertNotBlocked(UUID userA, UUID userB) {
        if (isBlockedEitherWay(userA, userB)) {
            throw new SocialBlockingExist("Operation blocked due to existing block relationship");
        }
    }
}
