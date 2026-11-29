package com.pawelec97.catalog.bulk;

import com.pawelec97.catalog.bulk.BulkJobService.BulkJobAccepted;
import com.pawelec97.catalog.bulk.BulkJobService.BulkJobReport;
import com.pawelec97.catalog.bulk.BulkJobService.BulkJobRequest;
import com.pawelec97.catalog.bulk.BulkJobService.BulkJobSummary;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Zmiana masowa (004, contracts/api.md): przyjęcie {@code 202}, status z raportem, ostatnie operacje. */
@RestController
public class BulkJobController {

    private final BulkJobService service;

    public BulkJobController(BulkJobService service) {
        this.service = service;
    }

    @PostMapping("/api/bulk-jobs")
    @ResponseStatus(HttpStatus.ACCEPTED)
    BulkJobAccepted create(@RequestBody BulkJobRequest request) {
        return service.create(request);
    }

    @GetMapping("/api/bulk-jobs/{id}")
    BulkJobReport get(@PathVariable long id) {
        return service.report(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bulk job not found"));
    }

    @GetMapping("/api/bulk-jobs")
    List<BulkJobSummary> recent(@RequestParam(defaultValue = "5") int limit) {
        return service.recent(limit);
    }
}
