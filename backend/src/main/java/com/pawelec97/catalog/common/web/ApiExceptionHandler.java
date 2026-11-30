package com.pawelec97.catalog.common.web;

import com.pawelec97.catalog.common.NotFoundException;
import com.pawelec97.catalog.common.ValidationException;
import jakarta.persistence.OptimisticLockException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * Błędy API jako {@code application/problem+json}: walidacja z mapą {@code errors} (pole → kod) —
 * backend jest źródłem prawdy walidacji, front pokazuje błędy przy polach (konstytucja II);
 * konflikt wersji jako {@code 409} (003, D1).
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ValidationException.class)
    ProblemDetail validation(ValidationException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setProperty("errors", e.errors());
        return problem;
    }

    /**
     * Wersja z formularza ≠ bieżąca ({@code ObjectOptimisticLockingFailureException} z zapisu produktu) albo
     * wyścig dwóch zapisów złapany przez {@code @Version} przy UPDATE ({@code OptimisticLockException} z flush).
     */
    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, OptimisticLockException.class})
    ProblemDetail versionConflict() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Product was changed by someone else. Reload the current version.");
        problem.setTitle("Conflict");
        return problem;
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    /** Inne statusy rzucane przez kontrolery — w tym samym formacie ProblemDetail. */
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> status(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(e.getBody());
    }
}
