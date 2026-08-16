package com.example.fauna.user.repository;

import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserRepositoryIntegrationTests extends IntegrationTestBase {

    @Autowired
    private UserRepository userRepository;

    @Test
    void usernameUniqueness_isCaseInsensitiveWhileOriginalCasingIsPreserved() {
        User original = TestDataUtil.createTestUser("KhLied");
        userRepository.saveAndFlush(original);

        User caseOnlyDuplicate = TestDataUtil.createTestUser("khlied");
        caseOnlyDuplicate.setEmail("another-user@example.com");

        assertEquals("KhLied", userRepository.findById(original.getUserId()).orElseThrow().getUsername());
        assertThrows(DataIntegrityViolationException.class,
                () -> userRepository.saveAndFlush(caseOnlyDuplicate));
    }
}
