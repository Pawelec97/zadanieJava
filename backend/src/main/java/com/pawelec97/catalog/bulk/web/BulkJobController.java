package com.pawelec97.catalog.bulk.web;

import com.pawelec97.catalog.bulk.service.BulkJobService;
import com.pawelec97.catalog.bulk.web.dto.BulkJobAcceptedResponse;
import com.pawelec97.catalog.bulk.web.dto.BulkJobReportResponse;
import com.pawelec97.catalog.bulk.web.dto.BulkJobRequest;
import com.pawelec97.catalog.bulk.web.dto.BulkJobSummaryResponse;
import com.pawelec97.catalog.bulk.web.mapper.BulkJobMapper;
import com.pawelec97.catalog.common.NotFoundException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Zmiana masowa (004, contracts/api.md): przyjęcie {@code 202}, status z raportem, ostatnie operacje. */
@RestController
public class BulkJobController {

    private final BulkJobService service;
    private final BulkJobMapper mapper;

    public BulkJobController(BulkJobService service, BulkJobMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @PostMapping("/api/bulk-jobs")
    @ResponseStatus(HttpStatus.ACCEPTED)
    BulkJobAcceptedResponse create(@RequestBody BulkJobRequest request) {
        return mapper.toResponse(service.create(mapper.toCommand(request)));
    }

    @GetMapping("/api/bulk-jobs/{id}")
    BulkJobReportResponse get(@PathVariable long id) {
        return service.findReport(id)
                .map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("Bulk job not found"));
    }

    @GetMapping("/api/bulk-jobs")
    List<BulkJobSummaryResponse> recent(@RequestParam(defaultValue = "5") int limit) {
        return mapper.toResponse(service.findRecent(limit));
    }
}
