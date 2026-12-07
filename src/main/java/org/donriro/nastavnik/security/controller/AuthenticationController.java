package org.donriro.nastavnik.security.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.config.common.exception.ApiError;
import org.donriro.nastavnik.security.exception.InvalidRefreshTokenException;
import org.donriro.nastavnik.security.principal.AuthenticationResult;
import org.donriro.nastavnik.user.dto.request.LoginRequest;
import org.donriro.nastavnik.user.dto.response.LoginResponse;
import org.donriro.nastavnik.user.service.AuthenticationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(
        name = "Аутентификация",
        description = "Вход в систему, обновление токенов, выход и получение CSRF-токена."
)
public class AuthenticationController {

    private static final String REFRESH_TOKEN_COOKIE = "refreshToken";
    private static final long REFRESH_TOKEN_MAX_AGE = 30L * 24 * 60 * 60;

    @Value("${app.security.cookie.secure}")
    private boolean cookieSecure;

    @Value("${app.security.cookie.same-site}")
    private String cookieSameSite;

    private final AuthenticationService authenticationService;

    @PostMapping("/login")
    @Operation(
            summary = "Вход в систему",
            description = """
                    Проверяет учетные данные пользователя.
                    Возвращает access JWT в теле ответа,
                    а refresh JWT устанавливает в HttpOnly cookie.

                    Для POST-запроса требуется CSRF-токен.
                    Предварительно получите его через GET /api/auth/csrf.
                    """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Пользователь успешно авторизован."
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Некорректные данные запроса.",
                    content = @Content(schema = @Schema(implementation = ApiError.class))
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Неверный логин или пароль.",
                    content = @Content(schema = @Schema(implementation = ApiError.class))
            ),
            @ApiResponse(
                    responseCode = "403",
                    description = "Отсутствует или недействителен CSRF-токен.",
                    content = @Content(schema = @Schema(implementation = ApiError.class))
            )
    })
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletResponse response
    ) {
        AuthenticationResult result = authenticationService.authenticate(request);

        ResponseCookie refreshTokenCookie = ResponseCookie
                .from(REFRESH_TOKEN_COOKIE, result.refreshToken())
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/api/auth")
                .maxAge(REFRESH_TOKEN_MAX_AGE)
                .sameSite(cookieSameSite)
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, refreshTokenCookie.toString());

        return ResponseEntity.ok(
                LoginResponse.from(result.user(), result.accessToken())
        );
    }

    @PostMapping("/refresh")
    @Operation(
            summary = "Обновление токенов",
            description = """
                    Проверяет refresh JWT из HttpOnly cookie.
                    При успехе возвращает новый access JWT
                    и устанавливает обновленный refresh JWT в cookie.

                    Для POST-запроса требуется CSRF-токен.
                    """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Токены успешно обновлены."
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "Refresh-токен отсутствует, истек или недействителен.",
                    content = @Content(schema = @Schema(implementation = ApiError.class))
            ),
            @ApiResponse(
                    responseCode = "403",
                    description = "Отсутствует или недействителен CSRF-токен.",
                    content = @Content(schema = @Schema(implementation = ApiError.class))
            )
    })
    public ResponseEntity<LoginResponse> refresh(
            @CookieValue(name = REFRESH_TOKEN_COOKIE, required = false)
            @Parameter(description = "Refresh JWT из HttpOnly cookie.")
            String rawRefreshToken,
            HttpServletResponse response
    ) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new InvalidRefreshTokenException("Недействительный refresh token.");
        }

        AuthenticationResult result = authenticationService.refresh(rawRefreshToken);

        ResponseCookie refreshTokenCookie = ResponseCookie
                .from(REFRESH_TOKEN_COOKIE, result.refreshToken())
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/api/auth")
                .maxAge(REFRESH_TOKEN_MAX_AGE)
                .sameSite(cookieSameSite)
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, refreshTokenCookie.toString());

        return ResponseEntity.ok(
                LoginResponse.from(result.user(), result.accessToken())
        );
    }

    @PostMapping("/logout")
    @Operation(
            summary = "Выход из системы",
            description = """
                    Отзывает refresh-токен и очищает HttpOnly cookie.
                    Для POST-запроса требуется CSRF-токен.
                    """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "204",
                    description = "Выход выполнен успешно."
            ),
            @ApiResponse(
                    responseCode = "403",
                    description = "Отсутствует или недействителен CSRF-токен.",
                    content = @Content(schema = @Schema(implementation = ApiError.class))
            )
    })
    public ResponseEntity<Void> logout(
            @CookieValue(name = REFRESH_TOKEN_COOKIE, required = false)
            @Parameter(description = "Refresh JWT из HttpOnly cookie.")
            String rawRefreshToken,
            HttpServletResponse response
    ) {
        authenticationService.logout(rawRefreshToken);

        ResponseCookie clearCookie = ResponseCookie
                .from(REFRESH_TOKEN_COOKIE, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/api/auth")
                .maxAge(0)
                .sameSite(cookieSameSite)
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, clearCookie.toString());

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/csrf")
    @Operation(
            summary = "Получение CSRF-токена",
            description = """
                    Возвращает CSRF-токен, необходимый для выполнения
                    защищенных POST, PUT, PATCH и DELETE запросов.

                    Полученный токен необходимо передавать
                    в заголовке X-XSRF-TOKEN.
                    """
    )
    @ApiResponse(
            responseCode = "200",
            description = "CSRF-токен успешно получен."
    )
    public CsrfToken csrf(
            @Parameter(hidden = true) CsrfToken csrfToken
    ) {
        return csrfToken;
    }
}
