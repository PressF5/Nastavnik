package org.donriro.nastavnik.config.common.exception;

import jakarta.persistence.OptimisticLockException;
import org.donriro.nastavnik.matching.exception.InvalidProfileMatchingRuleException;
import org.donriro.nastavnik.matching.exception.ProfileMatchingRuleAlreadyExistsException;
import org.donriro.nastavnik.matching.exception.ProfileMatchingRuleNotFoundException;
import org.donriro.nastavnik.profile.field.exception.*;
import org.donriro.nastavnik.profile.options.exception.ProfileFieldOptionsRequiredException;
import org.donriro.nastavnik.security.exception.InvalidRefreshTokenException;
import org.donriro.nastavnik.user.exception.*;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
        Map<String, List<String>> fieldErrors = new LinkedHashMap<>();

        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error -> fieldErrors
                        .computeIfAbsent(error.getField(), key -> new ArrayList<>())
                        .add(error.getDefaultMessage()));

        ApiError response = new ApiError(
                ErrorCode.VALIDATION_ERROR,
                "Некорректные данные запроса.",
                fieldErrors,
                Instant.now()
        );

        return ResponseEntity.badRequest().body(response);
    }

    @ExceptionHandler(EmailAlreadyExistsException.class)
    public ResponseEntity<ApiError> handleEmailAlreadyExists(EmailAlreadyExistsException exception) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.EMAIL_ALREADY_EXISTS, exception.getMessage());
    }

    @ExceptionHandler(MsuNotFoundException.class)
    public ResponseEntity<ApiError> handleMsuNotFound(MsuNotFoundException exception) {
        return buildError(HttpStatus.NOT_FOUND, ErrorCode.MSU_NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(EducationalOrganizationNotFoundException.class)
    public ResponseEntity<ApiError> handleEducationalOrganizationNotFound(EducationalOrganizationNotFoundException exception) {
        return buildError(HttpStatus.NOT_FOUND, ErrorCode.EDUCATIONAL_ORGANIZATION_NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(RoleNotFoundException.class)
    public ResponseEntity<ApiError> handleRoleNotFound(RoleNotFoundException exception) {
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.ROLE_NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(AdministratorAlreadyExistsException.class)
    public ResponseEntity<ApiError> handleAdministratorAlreadyExists(AdministratorAlreadyExistsException exception) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.ADMINISTRATOR_ALREADY_EXISTS, exception.getMessage());
    }

    @ExceptionHandler(InvalidRegistrationScopeException.class)
    public ResponseEntity<ApiError> handleInvalidRegistrationScope(InvalidRegistrationScopeException exception) {
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REGISTRATION_SCOPE, exception.getMessage());
    }

    @ExceptionHandler(InvalidRegistrationRoleException.class)
    public ResponseEntity<ApiError> handleInvalidRegistrationRole(InvalidRegistrationRoleException exception) {
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REGISTRATION_ROLE, exception.getMessage());
    }

    @ExceptionHandler(RegionNotInitializedException.class)
    public ResponseEntity<ApiError> handleRegionNotInitialized(RegionNotInitializedException exception) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.REGION_NOT_INITIALIZED, exception.getMessage());
    }

    @ExceptionHandler(RegionAlreadyExistsException.class)
    public ResponseEntity<ApiError> handleRegionAlreadyExists(RegionAlreadyExistsException exception) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.REGION_ALREADY_EXISTS, exception.getMessage());
    }

    @ExceptionHandler(RegionAlreadyInitializedException.class)
    public ResponseEntity<ApiError> handleRegionAlreadyInitialized(RegionAlreadyInitializedException exception) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.REGION_ALREADY_INITIALIZED, exception.getMessage());
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiError> handleInvalidCredentials(InvalidCredentialsException exception) {
        return buildError(HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_CREDENTIALS, exception.getMessage());
    }

    @ExceptionHandler(InvalidRefreshTokenException.class)
    public ResponseEntity<ApiError> handleInvalidRefreshToken(InvalidRefreshTokenException exception) {
        return buildError(HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_REFRESH_TOKEN, exception.getMessage());
    }

    @ExceptionHandler(ProfileFieldTypeChangeNotAllowedException.class)
    public ResponseEntity<ApiError> handleProfileFieldTypeChangeNotAllowed(ProfileFieldTypeChangeNotAllowedException exception) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.PROFILE_FIELD_TYPE_CHANGE_NOT_ALLOWED, exception.getMessage());
    }

    @ExceptionHandler(ProfileFieldNotFoundException.class)
    public ResponseEntity<ApiError> handleProfileFieldNotFound(ProfileFieldNotFoundException exception) {
        return buildError(HttpStatus.NOT_FOUND, ErrorCode.PROFILE_FIELD_NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(ProfileFieldAlreadyExistsException.class)
    public ResponseEntity<ApiError> handleProfileFieldAlreadyExists(ProfileFieldAlreadyExistsException exception) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.PROFILE_FIELD_ALREADY_EXISTS, exception.getMessage());
    }

    @ExceptionHandler(InactiveProfileFieldException.class)
    public ResponseEntity<ApiError> handleInactiveProfileField(InactiveProfileFieldException exception) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.INACTIVE_PROFILE_FIELD, exception.getMessage());
    }

    @ExceptionHandler(ProfileFieldOptionsRequiredException.class)
    public ResponseEntity<ApiError> handleProfileFieldOptionsRequired(ProfileFieldOptionsRequiredException exception) {
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.PROFILE_FIELD_OPTIONS_REQUIRED, exception.getMessage());
    }

    @ExceptionHandler(InvalidProfileMatchingRuleException.class)
    public ResponseEntity<ApiError> handleInvalidProfileMatchingRule(InvalidProfileMatchingRuleException exception) {
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PROFILE_MATCHING_RULE, exception.getMessage());
    }

    @ExceptionHandler(ProfileMatchingRuleAlreadyExistsException.class)
    public ResponseEntity<ApiError> handleProfileMatchingRuleAlreadyExists(ProfileMatchingRuleAlreadyExistsException exception) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.PROFILE_MATCHING_RULE_ALREADY_EXISTS, exception.getMessage());
    }

    @ExceptionHandler(ProfileMatchingRuleNotFoundException.class)
    public ResponseEntity<ApiError> handleProfileMatchingRuleNotFound(ProfileMatchingRuleNotFoundException exception) {
        return buildError(HttpStatus.NOT_FOUND, ErrorCode.PROFILE_MATCHING_RULE_NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler({StaleProfileFieldException.class, ObjectOptimisticLockingFailureException.class, OptimisticLockException.class})
    public ResponseEntity<ApiError> handleOptimisticLockConflict(RuntimeException exception) {
        if (exception instanceof StaleProfileFieldException staleException) {
            return buildError(HttpStatus.CONFLICT, ErrorCode.STALE_PROFILE_FIELD, staleException.getMessage());
        }

        return buildError(HttpStatus.CONFLICT, ErrorCode.STALE_PROFILE_FIELD, "Поле профиля было изменено другим запросом. Обновите данные и повторите операцию.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrityViolation(DataIntegrityViolationException exception) {
        String constraintName = findConstraintName(exception);

        return switch (constraintName) {
            case "uk_users_email" -> buildError(HttpStatus.CONFLICT, ErrorCode.EMAIL_ALREADY_EXISTS, "Пользователь с таким email уже зарегистрирован.");
            case "uk_users_one_region_admin" -> buildError(HttpStatus.CONFLICT, ErrorCode.REGION_ALREADY_INITIALIZED, "Региональный администратор уже зарегистрирован.");
            case "uk_region_code" -> buildError(HttpStatus.CONFLICT, ErrorCode.REGION_ALREADY_EXISTS, "Регион с таким кодом уже существует.");
            case "uk_users_one_msu_admin", "uk_users_one_oo_admin" -> buildError(HttpStatus.CONFLICT, ErrorCode.ADMINISTRATOR_ALREADY_EXISTS, "Для указанной территории уже существует администратор.");
            case "uk_mentorship_one_occupied_mentee" -> buildError(HttpStatus.CONFLICT, ErrorCode.DATA_INTEGRITY_VIOLATION, "У наставляемого уже есть ожидающая заявка или действующий наставник.");
            case "ex_academic_year_no_overlap" -> buildError(HttpStatus.CONFLICT, ErrorCode.ACADEMIC_YEAR_PERIOD_OVERLAP, "Период учебного года пересекается с другим учебным годом.");
            default -> buildError(HttpStatus.CONFLICT, ErrorCode.DATA_INTEGRITY_VIOLATION, "Операция конфликтует с ограничениями базы данных.");
        };
    }

    private String findConstraintName(Throwable exception) {
        Throwable current = exception;

        while (current != null) {
            if (current instanceof ConstraintViolationException violation) {
                return violation.getConstraintName() != null ? violation.getConstraintName() : "";
            }
            current = current.getCause();
        }
        return "";
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException exception) {
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiError> handleResponseStatusException(ResponseStatusException exception) {
        HttpStatusCode status = exception.getStatusCode();

        String message = exception.getReason() != null ? exception.getReason() : "Ошибка выполнения запроса.";

        return buildError(status, resolveErrorCode(status), message);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableMessage(HttpMessageNotReadableException exception) {
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST, "Некорректный формат тела запроса.");
    }

    /**
     * Последний обработчик для непредусмотренных ошибок.
     * Не раскрывает внутренние сведения приложения клиенту.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpectedException(Exception exception) {
        log.error("Непредусмотренная ошибка при обработке HTTP-запроса.", exception);

        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_SERVER_ERROR, "Внутренняя ошибка сервера.");
    }

    /**
     * Определяет код ошибки по HTTP-статусу.
     */
    private ErrorCode resolveErrorCode(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> ErrorCode.INVALID_REQUEST;
            case 401 -> ErrorCode.UNAUTHORIZED;
            case 403 -> ErrorCode.FORBIDDEN;
            case 404 -> ErrorCode.RESOURCE_NOT_FOUND;
            case 409 -> ErrorCode.RESOURCE_CONFLICT;
            default -> status.is5xxServerError() ? ErrorCode.INTERNAL_SERVER_ERROR : ErrorCode.REQUEST_FAILED;
        };
    }

    /**
     * Определяет общий код ошибки по HTTP-статусу.
     */
    private ErrorCode resolveErrorCode(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> ErrorCode.INVALID_REQUEST;
            case UNAUTHORIZED -> ErrorCode.UNAUTHORIZED;
            case FORBIDDEN -> ErrorCode.FORBIDDEN;
            case NOT_FOUND -> ErrorCode.RESOURCE_NOT_FOUND;
            case CONFLICT -> ErrorCode.RESOURCE_CONFLICT;
            default -> status.is5xxServerError() ? ErrorCode.INTERNAL_SERVER_ERROR : ErrorCode.REQUEST_FAILED;
        };
    }

    private ResponseEntity<ApiError> buildError(HttpStatusCode status, ErrorCode code, String message) {
        return ResponseEntity.status(status).body(new ApiError(code, message));
    }
}