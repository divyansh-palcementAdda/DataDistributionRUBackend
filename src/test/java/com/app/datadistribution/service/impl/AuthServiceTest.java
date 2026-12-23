package com.app.datadistribution.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.app.datadistribution.common.ApiResponse;
import com.app.datadistribution.dto.auth.LoginRequest;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.exception.AccessDeniedException;
import com.app.datadistribution.exception.AuthenticationFailedException;
import com.app.datadistribution.exception.GlobalExceptionHandler;
import com.app.datadistribution.mapper.UserMapper;
import com.app.datadistribution.notification.service.INotificationRealtimeService;
import com.app.datadistribution.repository.RoleRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.security.JwtService;
import com.app.datadistribution.service.interfaces.IActivityLogService;
import com.app.datadistribution.service.interfaces.IUserActivityService;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private UserMapper userMapper;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private IActivityLogService activityLogService;
    @Mock
    private IUserActivityService userActivityService;
    @Mock
    private INotificationRealtimeService notificationRealtimeService;

    @InjectMocks
    private AuthServiceImpl authService;

    private GlobalExceptionHandler exceptionHandler;
    private MockHttpServletRequest httpRequest;
    private User activeUser;

    @BeforeEach
    void setUp() {
        exceptionHandler = new GlobalExceptionHandler();
        httpRequest = new MockHttpServletRequest();
        httpRequest.setRemoteAddr("127.0.0.1");

        activeUser = User.builder()
                .username("counselor1")
                .email("counselor1@example.com")
                .password("encoded")
                .active(true)
                .locked(false)
                .emailVerified(true)
                .build();
        activeUser.setId(UUID.randomUUID());
    }

    @Test
    void login_UnknownIdentifier_ShouldThrowProperAuthenticationFailedExceptionHandledAs401() {
        when(userRepository.findByEmailIgnoreCaseOrUsernameIgnoreCase("missing@example.com", "missing@example.com"))
                .thenReturn(Optional.empty());

        LoginRequest req = new LoginRequest("missing@example.com", "secret");
        AuthenticationFailedException ex = assertThrows(
                AuthenticationFailedException.class,
                () -> authService.login(req, httpRequest));

        assertEquals("No account found with the provided email or username.", ex.getMessage());

        ResponseEntity<ApiResponse<Void>> response = exceptionHandler.handleAuthenticationFailed(ex);
        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertFalse(response.getBody().isSuccess());
        assertEquals(401, response.getBody().getStatus());
        assertEquals("No account found with the provided email or username.", response.getBody().getMessage());
    }

    @Test
    void login_IncorrectPassword_ShouldThrowProperAuthenticationFailedException() {
        when(userRepository.findByEmailIgnoreCaseOrUsernameIgnoreCase("counselor1", "counselor1"))
                .thenReturn(Optional.of(activeUser));
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        LoginRequest req = new LoginRequest("counselor1", "wrongPass");
        AuthenticationFailedException ex = assertThrows(
                AuthenticationFailedException.class,
                () -> authService.login(req, httpRequest));

        assertEquals("Incorrect password. Please check your password and try again.", ex.getMessage());
    }

    @Test
    void login_InactiveLockedOrUnverified_ShouldThrowProperExceptionsAndMessages() {
        activeUser.setActive(false);
        when(userRepository.findByEmailIgnoreCaseOrUsernameIgnoreCase("counselor1", "counselor1"))
                .thenReturn(Optional.of(activeUser));

        LoginRequest req = new LoginRequest("counselor1", "pass");
        AccessDeniedException inactiveEx = assertThrows(
                AccessDeniedException.class,
                () -> authService.login(req, httpRequest));
        assertEquals("Your account is inactive. Please contact your administrator.", inactiveEx.getMessage());

        activeUser.setActive(true);
        activeUser.setLocked(true);
        AccessDeniedException lockedEx = assertThrows(
                AccessDeniedException.class,
                () -> authService.login(req, httpRequest));
        assertEquals("Your account is locked. Please contact your administrator.", lockedEx.getMessage());

        activeUser.setLocked(false);
        activeUser.setEmailVerified(false);
        AuthenticationFailedException unverifiedEx = assertThrows(
                AuthenticationFailedException.class,
                () -> authService.login(req, httpRequest));
        assertEquals("Your email address is not verified yet. Please verify your email before logging in.",
                unverifiedEx.getMessage());
    }
}
