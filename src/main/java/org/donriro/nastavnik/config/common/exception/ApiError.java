package org.donriro.nastavnik.config.common.exception;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Schema(description = "Стандартный формат ошибки API.")
public record ApiError(

        @Schema(
                description = "Машиночитаемый код ошибки.",
                example = "VALIDATION_ERROR"
        )
        ErrorCode code,

        @Schema(
                description = "Описание ошибки.",
                example = "Некорректные данные запроса."
        )
        String message,

        @Schema(
                description = "Ошибки валидации по отдельным полям.",
                example = "{\"email\":[\"Некорректный адрес электронной почты.\"]}"
        )
        Map<String, List<String>> fieldErrors,

        @Schema(
                description = "Время возникновения ошибки.",
                type = "string",
                format = "date-time"
        )
        Instant timestamp
) {

    /**
     * Конструктор для ошибок без ошибок отдельных полей.
     * Сохраняет совместимость с существующими обработчиками.
     */
    public ApiError(ErrorCode code, String message) {
        this(code, message, Map.of(), Instant.now());
    }

    public ApiError {
        fieldErrors = fieldErrors == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(fieldErrors));

        timestamp = timestamp == null
                ? Instant.now()
                : timestamp;
    }
}
