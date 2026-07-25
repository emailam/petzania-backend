package com.example.fauna.social.util;

import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.social.repository.BlockRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BlockGuardTest {

    @Mock private BlockRepository blockRepository;
    @InjectMocks private BlockGuard blockGuard;

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void isBlockedEitherWay_forwardBlock_true() {
        when(blockRepository.existsByBlockerIdAndBlockedId(a, b)).thenReturn(true);
        assertTrue(blockGuard.isBlockedEitherWay(a, b));
    }

    @Test
    void isBlockedEitherWay_reverseBlock_true() {
        when(blockRepository.existsByBlockerIdAndBlockedId(a, b)).thenReturn(false);
        when(blockRepository.existsByBlockerIdAndBlockedId(b, a)).thenReturn(true);
        assertTrue(blockGuard.isBlockedEitherWay(a, b));
    }

    @Test
    void isBlockedEitherWay_noBlock_false() {
        when(blockRepository.existsByBlockerIdAndBlockedId(a, b)).thenReturn(false);
        when(blockRepository.existsByBlockerIdAndBlockedId(b, a)).thenReturn(false);
        assertFalse(blockGuard.isBlockedEitherWay(a, b));
    }

    @Test
    void isBlockedEitherWay_sameUser_shortCircuitsToFalse() {
        assertFalse(blockGuard.isBlockedEitherWay(a, a));
    }

    @Test
    void isBlockedEitherWay_nullUser_false() {
        assertFalse(blockGuard.isBlockedEitherWay(a, null));
        assertFalse(blockGuard.isBlockedEitherWay(null, b));
    }

    @Test
    void assertNotBlocked_whenBlocked_throws() {
        when(blockRepository.existsByBlockerIdAndBlockedId(a, b)).thenReturn(true);
        assertThrows(SocialBlockingExist.class, () -> blockGuard.assertNotBlocked(a, b));
    }

    @Test
    void assertNotBlocked_whenNotBlocked_passes() {
        lenient().when(blockRepository.existsByBlockerIdAndBlockedId(a, b)).thenReturn(false);
        lenient().when(blockRepository.existsByBlockerIdAndBlockedId(b, a)).thenReturn(false);
        assertDoesNotThrow(() -> blockGuard.assertNotBlocked(a, b));
    }
}
