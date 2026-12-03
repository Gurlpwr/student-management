package tn.esprit.studentmanagement.exceptions;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tn.esprit.studentmanagement.controllers.GradeController;

import java.time.Instant;
import java.util.Map;

@RestControllerAdvice(assignableTypes = GradeController.class)
public class GradeExceptionHandler {

    @ExceptionHandler(GradeNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(GradeNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                "timestamp", Instant.now().toString(),
                "status", HttpStatus.NOT_FOUND.value(),
                "error", "Not Found",
                "message", ex.getMessage()
        ));
    }

    @ExceptionHandler(InvalidGradeException.class)
    public ResponseEntity<Map<String, Object>> handleInvalid(InvalidGradeException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                "timestamp", Instant.now().toString(),
                "status", HttpStatus.BAD_REQUEST.value(),
                "error", "Bad Request",
                "message", ex.getMessage()
        ));
    }
}
