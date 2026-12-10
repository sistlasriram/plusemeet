package com.pulsemeet.service;

import com.pulsemeet.dto.user.E2eeBackupDto;
import com.pulsemeet.dto.user.E2eeBackupRequest;
import com.pulsemeet.dto.user.UpdateProfileRequest;
import com.pulsemeet.dto.user.UserSummaryDto;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ResourceNotFoundException;
import com.pulsemeet.mapper.UserMapper;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.UserRepository;
import com.pulsemeet.security.InputSanitizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, new UserMapper(), new InputSanitizer());
    }

    @Test
    void updateProfile_sanitizesFieldsAndRejectsJavascriptAvatarUrl() {
        User user = new User();
        user.setId("u1");
        user.setName("Alice");
        user.setEmail("alice@example.com");

        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserSummaryDto updated = userService.updateProfile("u1", new UpdateProfileRequest(
                "Alice <i>Pro</i>",
                "Working on PulseMeet",
                "https://cdn.example.com/alice.png"
        ));

        assertThat(updated.name()).isEqualTo("Alice Pro");
        assertThat(updated.about()).isEqualTo("Working on PulseMeet");
        assertThat(updated.avatarUrl()).isEqualTo("https://cdn.example.com/alice.png");

        assertThatThrownBy(() -> userService.updateProfile("u1", new UpdateProfileRequest(
                null, null, "javascript:alert(1)")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void searchUsers_returnsEmptyOnBlankQuery() {
        assertThat(userService.searchUsers("   ", "u1", 10)).isEmpty();
        verifyNoInteractions(userRepository);
    }

    @Test
    void searchUsers_delegatesEscapedQuery() {
        User bob = new User();
        bob.setId("u2");
        bob.setName("Bob");
        bob.setEmail("bob@example.com");
        when(userRepository.searchUsersExcludingSelf(anyString(), eq("u1"), any()))
                .thenReturn(List.of(bob));

        List<UserSummaryDto> results = userService.searchUsers("bob", "u1", 10);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).email()).isEqualTo("bob@example.com");
    }

    @Test
    void blockAndUnblockUser_updatesBlockedUserIds() {
        User alice = new User();
        alice.setId("u1");
        alice.setName("Alice");

        User bob = new User();
        bob.setId("u2");
        bob.setName("Bob");

        when(userRepository.findById("u1")).thenReturn(Optional.of(alice));
        when(userRepository.findById("u2")).thenReturn(Optional.of(bob));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserSummaryDto blocked = userService.blockUser("u1", "u2");
        assertThat(blocked.blockedUserIds()).containsExactly("u2");

        UserSummaryDto unblocked = userService.unblockUser("u1", "u2");
        assertThat(unblocked.blockedUserIds()).isEmpty();
    }

    @Test
    void saveAndGetE2eeKeyBackup_persistsEncryptedBlobAndThrowsWhenMissing() {
        User user = new User();
        user.setId("u1");
        user.setName("Alice");
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> userService.getE2eeKeyBackup("u1"))
                .isInstanceOf(ResourceNotFoundException.class);

        UserSummaryDto updated = userService.saveE2eeKeyBackup("u1",
                new E2eeBackupRequest("{\"v\":1,\"ciphertextB64\":\"abc\"}", "{\"kty\":\"EC\"}"));
        assertThat(updated.hasE2eeKeyBackup()).isTrue();
        assertThat(updated.publicKeyJwk()).isEqualTo("{\"kty\":\"EC\"}");

        E2eeBackupDto backup = userService.getE2eeKeyBackup("u1");
        assertThat(backup.encryptedBackup()).isEqualTo("{\"v\":1,\"ciphertextB64\":\"abc\"}");
        assertThat(backup.publicKeyJwk()).isEqualTo("{\"kty\":\"EC\"}");
    }
}
