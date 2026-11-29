package com.pawelec97.catalog;

import com.pawelec97.catalog.product.ListParametersException;
import com.pawelec97.catalog.product.ProductValidationException;
import jakarta.persistence.OptimisticLockException;
import java.util.Map;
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

    @ExceptionHandler(ListParametersException.class)
    ProblemDetail listParameters(ListParametersException e) {
        return badRequest("Invalid request parameters", e.errors());
    }

    @ExceptionHandler(ProductValidationException.class)
    ProblemDetail productValidation(ProductValidationException e) {
        return badRequest("Product validation failed", e.fieldErrors());
    }

    /**
     * Wersja z formularza ≠ bieżąca ({@code ObjectOptimisticLockingFailureException} z ProductService) albo
     * wyścig dwóch zapisów złapany przez {@code @Version} przy UPDATE ({@code OptimisticLockException} z flush).
     */
    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, OptimisticLockException.class})
    ProblemDetail versionConflict() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Product was changed by someone else. Reload the current version.");
        problem.setTitle("Conflict");
        return problem;
    }

    /** 404 i inne statusy rzucane przez kontrolery — w tym samym formacie ProblemDetail. */
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> status(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(e.getBody());
    }

    private static ProblemDetail badRequest(String detail, Map<String, String> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problem.setProperty("errors", errors);
        return problem;
    }
}
