package org.donriro.nastavnik.config.common.exception;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ApiError(
        ErrorCode code,
        String message,
        Map<String, List<String>> fieldErrors,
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
