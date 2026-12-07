package com.example.nodus.config;

import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.entity.User;
import com.example.nodus.exception.UnauthorizedException;
import com.example.nodus.service.AuthService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthInterceptorTest {

    @Mock
    private AuthService authService;

    @InjectMocks
    private AuthInterceptor authInterceptor;

    @Test
    void preHandleBypassesOptionsPreflightRequests() {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/books");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = authInterceptor.preHandle(request, response, new Object());

        assertThat(allowed).isTrue();
        verifyNoInteractions(authService);
    }

    @Test
    void preHandleRejectsMissingOrBlankAuthorizationHeader() {
        MockHttpServletRequest missing = new MockHttpServletRequest("GET", "/books");
        MockHttpServletRequest blank = new MockHttpServletRequest("GET", "/books");
        blank.addHeader("Authorization", "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> authInterceptor.preHandle(missing, response, new Object()))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authInterceptor.preHandle(blank, response, new Object()))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void preHandleExtractsBearerTokenCaseInsensitivelyAndStoresAttributes() {
        User user = new User();
        user.setId(1L);
        user.setName("Arman Daniswara");
        UserProfileResponse profile = new UserProfileResponse(1L, "Arman Daniswara", "arman@nodus.local", null, null);
        when(authService.authenticate("abc-token")).thenReturn(user);
        when(authService.toUserProfile(user)).thenReturn(profile);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/me");
        request.addHeader("Authorization", "bearer   abc-token  ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = authInterceptor.preHandle(request, response, new Object());

        assertThat(allowed).isTrue();
        assertThat(request.getAttribute(AuthInterceptor.ATTR_CURRENT_USER)).isSameAs(profile);
        assertThat(request.getAttribute(AuthInterceptor.ATTR_CURRENT_TOKEN)).isEqualTo("abc-token");
    }

    @Test
    void preHandleAcceptsRawTokenWithoutBearerPrefixAndPropagatesAuthFailure() {
        User user = new User();
        user.setId(2L);
        UserProfileResponse profile = new UserProfileResponse(2L, "Rina Kusuma", "rina@nodus.local", null, null);
        when(authService.authenticate("raw-token")).thenReturn(user);
        when(authService.toUserProfile(user)).thenReturn(profile);
        when(authService.authenticate("expired")).thenThrow(new UnauthorizedException("kedaluwarsa"));

        MockHttpServletRequest rawRequest = new MockHttpServletRequest("GET", "/books");
        rawRequest.addHeader("Authorization", "  raw-token  ");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(authInterceptor.preHandle(rawRequest, response, new Object())).isTrue();
        assertThat(rawRequest.getAttribute(AuthInterceptor.ATTR_CURRENT_USER)).isSameAs(profile);
        assertThat(rawRequest.getAttribute(AuthInterceptor.ATTR_CURRENT_TOKEN)).isEqualTo("raw-token");

        MockHttpServletRequest expiredRequest = new MockHttpServletRequest("GET", "/books");
        expiredRequest.addHeader("Authorization", "Bearer expired");
        assertThatThrownBy(() -> authInterceptor.preHandle(expiredRequest, response, new Object()))
                .isInstanceOf(UnauthorizedException.class);
    }
}
