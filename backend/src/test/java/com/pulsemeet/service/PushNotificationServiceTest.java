package com.pulsemeet.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PushNotificationServiceTest {

    @Mock private UserRepository userRepository;

    private PushNotificationService pushService;

    @BeforeEach
    void setUp() {
        pushService = new PushNotificationService(userRepository, new ObjectMapper(), "", "");
    }

    @Test
    void registerAndRemoveToken_updatesUserTokensWithoutDuplicates() {
        User user = new User();
        user.setId("u1");
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));

        pushService.registerToken("u1", "fcm-token-1");
        pushService.registerToken("u1", "fcm-token-1");
        assertThat(user.getFcmTokens()).containsExactly("fcm-token-1");

        pushService.removeToken("u1", "fcm-token-1");
        assertThat(user.getFcmTokens()).isEmpty();
        verify(userRepository, times(2)).save(user);
    }
}
