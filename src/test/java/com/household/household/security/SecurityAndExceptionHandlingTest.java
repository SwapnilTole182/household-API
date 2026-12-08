package com.household.household.security;

import com.household.household.dto.response.ErrorResponse;
import com.household.household.exception.GlobalExceptionHandler;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.context.request.ServletWebRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SecurityAndExceptionHandlingTest {

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private CustomUserDetailsService userDetailsService;

    @Mock
    private FilterChain filterChain;

    @Test
    void globalExceptionHandler_returnsForbiddenForAuthorizationDeniedException() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/ac");

        ResponseEntity<ErrorResponse> response = handler.handleAccessDeniedException(
                new AuthorizationDeniedException("Access Denied"),
                new ServletWebRequest(request)
        );

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(403, response.getBody().getStatus());
        assertEquals("FORBIDDEN", response.getBody().getError());
        assertEquals("/api/ac", response.getBody().getPath());
    }

    @Test
    void jwtFilter_returnsUnauthorizedWhenUserFromValidTokenNoLongerExists() throws Exception {
        SecurityContextHolder.clearContext();
        JwtFilter filter = new JwtFilter(jwtUtil, userDetailsService);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/ac");
        request.addHeader("Authorization", "Bearer valid.jwt.token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(jwtUtil.extractUsername("valid.jwt.token")).thenReturn("deleted@gmail.com");
        when(userDetailsService.loadUserByUsername("deleted@gmail.com"))
                .thenThrow(new UsernameNotFoundException("User not found"));

        filter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("user not found"));
        verify(filterChain, never()).doFilter(any(), any());
    }
}
