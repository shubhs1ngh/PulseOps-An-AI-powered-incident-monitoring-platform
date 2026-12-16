package com.pulseops.exception;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.http.*;
import org.springframework.web.context.request.WebRequest;

@RestControllerAdvice
public class ApiErrors extends ResponseEntityExceptionHandler {
    public record ErrorBody(int status, String message, Map<String, String> fieldErrors) {}

    private final ObjectMapper json;

    public ApiErrors(ObjectMapper json) {
        this.json = json;
    }

    // Authentication filters run before controllers, so they write the response directly.
    public void write(HttpServletResponse response, int code, String message) throws IOException {
        response.setStatus(code);
        response.setContentType("application/json");
        json.writeValue(response.getOutputStream(), new ErrorBody(code, message, Map.of()));
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception error, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String,String> fields = new HashMap<>();
        String message = HttpStatus.valueOf(status.value()).getReasonPhrase();
        if (error instanceof MethodArgumentNotValidException invalid) {
            for (var field : invalid.getBindingResult().getFieldErrors()) {
                fields.put(field.getField(), field.getDefaultMessage());
            }
        }
        if (error instanceof ResponseStatusException rejected) {
            message = rejected.getReason();
        }
        return new ResponseEntity<>(new ErrorBody(status.value(), message, fields), headers, status);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ErrorBody> unavailable() {
        return ResponseEntity.status(503).body(new ErrorBody(503, "Storage unavailable", Map.of()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorBody> unexpected() {
        return ResponseEntity.status(500).body(new ErrorBody(500, "Unexpected error", Map.of()));
    }
}
