package org.donriro.nastavnik.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.security.principal.CustomUserDetailsService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;

    private static final String CURRENT_CONSENT_VERSION = "2026-12-24-v1";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        String authorizationHeader = request.getHeader("Authorization");
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authorizationHeader.substring(7);
        try {
            Claims claims = jwtService.parseToken(token);
            String email = claims.getSubject();
            CustomUserDetails userDetails = (CustomUserDetails) userDetailsService.loadUserByUsername(email);

            if (!userDetails.isEnabled() || !userDetails.isAccountNonLocked()) {
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
            SecurityContextHolder.getContext().setAuthentication(authentication);


            if (!userDetails.getUser().isPersonalDataConsentGiven()
                    || !CURRENT_CONSENT_VERSION.equals(userDetails.getUser().getPersonalDataConsentVersion())) {
                if (!isAllowedDuringConsent(request)) {
                    response.sendError(HttpServletResponse.SC_FORBIDDEN, "Необходимо предоставить согласие на обработку персональных данных.");
                    return;
                }
            }

            if (userDetails.getUser().isMustChangePassword() && !isAllowedDuringPasswordChange(request)) {
                SecurityContextHolder.clearContext();
                response.sendError(HttpServletResponse.SC_FORBIDDEN, "Требуется сменить временный пароль.");
                return;
            }

        } catch (JwtException exception) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }

    private boolean isAllowedDuringConsent(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.startsWith("/api/personal-data-consent/")
                || "/api/auth/logout".equals(path)
                || "/api/auth/refresh".equals(path)
                || "/api/auth/csrf".equals(path)
                || "/api/users/me/password/initial".equals(path)
                || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    private boolean isAllowedDuringPasswordChange(HttpServletRequest request) {
        String path = request.getServletPath();

        return "/api/users/me/password/initial".equals(path)
                || "/api/auth/logout".equals(path)
                || "/api/auth/refresh".equals(path)
                || "/api/auth/csrf".equals(path);
    }
}
