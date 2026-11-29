package com.pawelec97.catalog;

import com.pawelec97.catalog.product.ListParametersException;
import com.pawelec97.catalog.product.ProductValidationException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Błędy walidacji jako {@code application/problem+json} z mapą {@code errors} (pole → kod) —
 * backend jest źródłem prawdy walidacji, front pokazuje błędy przy polach (konstytucja II).
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ListParametersException.class)
    ProblemDetail listParameters(ListParametersException e) {
        return badRequest("Invalid list parameters", e.errors());
    }

    @ExceptionHandler(ProductValidationException.class)
    ProblemDetail productValidation(ProductValidationException e) {
        return badRequest("Product validation failed", e.fieldErrors());
    }

    private static ProblemDetail badRequest(String detail, Map<String, String> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problem.setProperty("errors", errors);
        return problem;
    }
}
