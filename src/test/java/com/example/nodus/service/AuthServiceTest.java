package com.example.nodus.service;

import com.example.nodus.dto.AuthTokenResponse;
import com.example.nodus.dto.LoginRequest;
import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.entity.User;
import com.example.nodus.exception.UnauthorizedException;
import com.example.nodus.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder(4);

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AuthService authService;

    @Test
    void loginWithValidEmailReturnsTokenAndAuthenticates() {
        User user = createUser(1L, "Arman Daniswara", "arman@nodus.local", "kmzwa8awa");
        when(userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull("arman@nodus.local")).thenReturn(Optional.of(user));
        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(user));

        AuthTokenResponse response = authService.login(new LoginRequest("arman@nodus.local", "kmzwa8awa"));

        assertThat(response.token()).isNotBlank();
        assertThat(response.token().split("\\.")).hasSize(3);
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.user().name()).isEqualTo("Arman Daniswara");
        assertThat(response.user().email()).isEqualTo("arman@nodus.local");

        User authenticated = authService.authenticate(response.token());
        assertThat(authenticated.getId()).isEqualTo(1L);

        // Tampered JWT signature must be rejected
        String tampered = response.token().substring(0, response.token().length() - 2) + "xx";
        assertThatThrownBy(() -> authService.authenticate(tampered))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void loginRejectsPlainUsernameInsteadOfEmail() {
        assertThatThrownBy(() -> authService.login(new LoginRequest("Arman Daniswara", "kmzwa8awa")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Email atau password salah");

        verifyNoInteractions(userRepository);
    }

    @Test
    void loginWithWrongPasswordThrowsUnauthorized() {
        User user = createUser(1L, "Arman Daniswara", "arman@nodus.local", "kmzwa8awa");
        when(userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull("arman@nodus.local")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("arman@nodus.local", "salah")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Email atau password salah");
    }

    @Test
    void loginWithUnknownEmailThrowsUnauthorized() {
        when(userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull("tidak-ada@nodus.local")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("tidak-ada@nodus.local", "kmzwa8awa")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Email atau password salah");
    }

    @Test
    void logoutRevokesTokenAndInvalidatesSubsequentAuthenticate() {
        User user = createUser(1L, "Arman Daniswara", "arman@nodus.local", "kmzwa8awa");
        when(userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull("arman@nodus.local")).thenReturn(Optional.of(user));

        AuthTokenResponse response = authService.login(new LoginRequest("arman@nodus.local", "kmzwa8awa"));
        authService.logout(response.token());

        assertThatThrownBy(() -> authService.authenticate(response.token()))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.logout(response.token()))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void authenticateRejectsBlankAndUnknownTokens() {
        assertThatThrownBy(() -> authService.authenticate(null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.authenticate("   "))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.authenticate("token-palsu"))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void loginNormalizesEmailAndAuthenticateRejectsDeletedUser() {
        User user = createUser(1L, "Arman Daniswara", "arman@nodus.local", "kmzwa8awa");
        when(userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull("arman@nodus.local")).thenReturn(Optional.of(user));
        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.empty());

        AuthTokenResponse response = authService.login(new LoginRequest("  ARMAN@nodus.local  ", "kmzwa8awa"));

        assertThatThrownBy(() -> authService.authenticate(response.token()))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void logoutRejectsNullOrBlankToken() {
        assertThatThrownBy(() -> authService.logout(null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.logout("   "))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void loginRejectsUnencryptedPlaintextPassword() {
        User legacyPlaintextUser = new User();
        legacyPlaintextUser.setId(9L);
        legacyPlaintextUser.setName("Legacy User");
        legacyPlaintextUser.setEmail("legacy@nodus.local");
        legacyPlaintextUser.setPassword("kmzwa8awa");
        when(userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull("legacy@nodus.local"))
                .thenReturn(Optional.of(legacyPlaintextUser));

        assertThatThrownBy(() -> authService.login(new LoginRequest("legacy@nodus.local", "kmzwa8awa")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Email atau password salah");
    }

    @Test
    void toUserProfileMapsAllUserFields() {
        User user = createUser(7L, "Rina Kusuma", "rina@nodus.local", "secret");

        UserProfileResponse profile = authService.toUserProfile(user);

        assertThat(profile.id()).isEqualTo(7L);
        assertThat(profile.name()).isEqualTo("Rina Kusuma");
        assertThat(profile.email()).isEqualTo("rina@nodus.local");
        assertThat(profile.createdAt()).isEqualTo(user.getCreatedAt());
        assertThat(profile.updatedAt()).isEqualTo(user.getUpdatedAt());
    }

    private User createUser(Long id, String name, String email, String password) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setEmail(email);
        user.setPassword(ENCODER.encode(password));
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        return user;
    }
}
