package org.emsi.HabitFlowProject.security;

import org.emsi.HabitFlowProject.entity.Client;
import org.emsi.HabitFlowProject.testutil.TestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtFilterTest {

    private static final long ACCESS_MS = 300_000L;
    private static final long REFRESH_MS = 604_800_000L;

    private JwtService jwtService;
    private UserDetailsService userDetailsService;
    private JwtFilter filter;
    private Client user;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private MockFilterChain chain;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        jwtService = TestData.jwtService(ACCESS_MS, REFRESH_MS);
        userDetailsService = mock(UserDetailsService.class);
        filter = new JwtFilter(jwtService, userDetailsService);
        user = TestData.client(1L, "fatima@emsi.ma");
        when(userDetailsService.loadUserByUsername("fatima@emsi.ma")).thenReturn(user);

        request = new MockHttpServletRequest("GET", "/client/profile");
        request.setServletPath("/client/profile");
        response = new MockHttpServletResponse();
        chain = new MockFilterChain();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void bearer(String token) {
        request.addHeader("Authorization", "Bearer " + token);
    }

    @Test
    void noAuthorizationHeader_continuesChainWithoutAuthentication() throws Exception {
        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(userDetailsService, never()).loadUserByUsername(anyString());
    }

    @Test
    void nonBearerHeader_isIgnored() throws Exception {
        request.addHeader("Authorization", "Basic dXNlcjpwYXNz");

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void validAccessToken_authenticatesTheUserWithItsAuthorities() throws Exception {
        bearer(jwtService.generateAccessToken(user));

        filter.doFilter(request, response, chain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.getPrincipal()).isSameAs(user);
        assertThat(authentication.getAuthorities()).extracting("authority").containsExactly("CLIENT");
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void refreshTokenUsedAsBearer_doesNotAuthenticate() throws Exception {
        bearer(jwtService.generateRefreshToken(user));

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
        verify(userDetailsService, never()).loadUserByUsername(anyString());
    }

    @Test
    void malformedToken_doesNotAuthenticateAndDoesNotCrash() throws Exception {
        bearer("this.is.garbage");

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void expiredToken_doesNotAuthenticate() throws Exception {
        JwtService expiredIssuer = TestData.jwtService(-1_000L, REFRESH_MS);
        JwtFilter expiredFilter = new JwtFilter(expiredIssuer, userDetailsService);
        bearer(expiredIssuer.generateAccessToken(user));

        expiredFilter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void tokenSignedWithAnotherKey_doesNotAuthenticate() throws Exception {
        JwtService attacker = TestData.jwtService(TestData.OTHER_SECRET_B64, ACCESS_MS, REFRESH_MS);
        bearer(attacker.generateAccessToken(user));

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void tokenForAnotherUserThanTheLoadedOne_doesNotAuthenticate() throws Exception {
        Client other = TestData.client(2L, "other@emsi.ma");
        // le token est émis pour "other", mais le UserDetailsService renvoie "fatima" pour cet email
        when(userDetailsService.loadUserByUsername("other@emsi.ma")).thenReturn(user);
        bearer(jwtService.generateAccessToken(other));

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void authPaths_areSkippedEvenWithABearerHeader() throws Exception {
        request.setServletPath("/api/v1/auth/login");
        bearer(jwtService.generateAccessToken(user));

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(userDetailsService, never()).loadUserByUsername(anyString());
    }

    @Test
    void validTokenForADeletedAccountLeavesTheRequestUnauthenticated() throws Exception {
        bearer(jwtService.generateAccessToken(user));
        when(userDetailsService.loadUserByUsername(user.getEmail()))
                .thenThrow(new UsernameNotFoundException("Deleted account"));

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
