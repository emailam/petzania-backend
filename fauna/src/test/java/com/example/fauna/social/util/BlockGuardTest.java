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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BlockGuardTest {

    @Mock private BlockRepository blockRepository;
    @InjectMocks private BlockGuard blockGuard;

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void assertNotBlocked_forwardBlock_throws() {
        when(blockRepository.existsByBlockerIdAndBlockedId(a, b)).thenReturn(true);

        assertThrows(SocialBlockingExist.class, () -> blockGuard.assertNotBlocked(a, b));

        verify(blockRepository, never()).existsByBlockerIdAndBlockedId(b, a);
    }

    @Test
    void assertNotBlocked_reverseBlock_throws() {
        when(blockRepository.existsByBlockerIdAndBlockedId(a, b)).thenReturn(false);
        when(blockRepository.existsByBlockerIdAndBlockedId(b, a)).thenReturn(true);

        assertThrows(SocialBlockingExist.class, () -> blockGuard.assertNotBlocked(a, b));
    }

    @Test
    void assertNotBlocked_noBlock_passes() {
        when(blockRepository.existsByBlockerIdAndBlockedId(a, b)).thenReturn(false);
        when(blockRepository.existsByBlockerIdAndBlockedId(b, a)).thenReturn(false);

        assertDoesNotThrow(() -> blockGuard.assertNotBlocked(a, b));
    }

    @Test
    void assertNotBlocked_sameUser_passesWithoutRepositoryLookup() {
        assertDoesNotThrow(() -> blockGuard.assertNotBlocked(a, a));
        verifyNoInteractions(blockRepository);
    }

    @Test
    void assertNotBlocked_nullUser_passesWithoutRepositoryLookup() {
        assertDoesNotThrow(() -> blockGuard.assertNotBlocked(a, null));
        assertDoesNotThrow(() -> blockGuard.assertNotBlocked(null, b));
        verifyNoInteractions(blockRepository);
    }
}
