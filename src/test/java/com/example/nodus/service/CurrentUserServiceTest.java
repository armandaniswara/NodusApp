package com.example.nodus.service;

import com.example.nodus.entity.User;
import com.example.nodus.exception.NotFoundException;
import com.example.nodus.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CurrentUserServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CurrentUserService currentUserService;

    @Test
    void resolveCurrentUserByExplicitIdReturnsUserOrThrowsNotFound() {
        User user = createUser(5L, "Arman Daniswara");
        when(userRepository.findByIdAndDeletedAtIsNull(5L)).thenReturn(Optional.of(user));
        when(userRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.empty());

        assertThat(currentUserService.resolveCurrentUser(5L)).isSameAs(user);
        assertThatThrownBy(() -> currentUserService.resolveCurrentUser(99L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void resolveCurrentUserWithNullHeaderReturnsFirstExistingUser() {
        User existing = createUser(1L, "Arman Daniswara");
        when(userRepository.findFirstByDeletedAtIsNullOrderByIdAsc()).thenReturn(Optional.of(existing));

        assertThat(currentUserService.resolveCurrentUser(null)).isSameAs(existing);
    }

    @Test
    void resolveCurrentUserCreatesDefaultUserWhenEmpty() {
        when(userRepository.findFirstByDeletedAtIsNullOrderByIdAsc()).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User created = inv.getArgument(0);
            created.setId(1L);
            return created;
        });

        User resolved = currentUserService.resolveCurrentUser(null);

        assertThat(resolved.getId()).isEqualTo(1L);
        assertThat(resolved.getName()).isEqualTo("default_user");
        assertThat(resolved.getEmail()).isEqualTo("default@nodus.local");
    }

    @Test
    void resolveCurrentUserRecoversFromConcurrentDefaultUserInsert() {
        User winner = createUser(1L, "default_user");
        when(userRepository.findFirstByDeletedAtIsNullOrderByIdAsc()).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));
        when(userRepository.findByNameAndDeletedAtIsNull("default_user")).thenReturn(Optional.of(winner));

        assertThat(currentUserService.resolveCurrentUser(null)).isSameAs(winner);
    }

    @Test
    void resolveCurrentUserForUpdateLocksResolvedUserOrThrowsNotFound() {
        User user = createUser(3L, "Rina Kusuma");
        when(userRepository.findByIdAndDeletedAtIsNull(3L)).thenReturn(Optional.of(user));
        when(userRepository.findActiveByIdForUpdate(3L)).thenReturn(Optional.of(user));

        assertThat(currentUserService.resolveCurrentUserForUpdate(3L)).isSameAs(user);

        when(userRepository.findActiveByIdForUpdate(3L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> currentUserService.resolveCurrentUserForUpdate(3L))
                .isInstanceOf(NotFoundException.class);
    }

    private User createUser(Long id, String name) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        return user;
    }
}
