package com.pawelec97.catalog.bulk.web.mapper;

import com.pawelec97.catalog.bulk.repository.BulkJobReport;
import com.pawelec97.catalog.bulk.repository.BulkJobSummary;
import com.pawelec97.catalog.bulk.service.BulkJobAccepted;
import com.pawelec97.catalog.bulk.service.BulkJobCommand;
import com.pawelec97.catalog.bulk.web.dto.BulkJobAcceptedResponse;
import com.pawelec97.catalog.bulk.web.dto.BulkJobReportResponse;
import com.pawelec97.catalog.bulk.web.dto.BulkJobRequest;
import com.pawelec97.catalog.bulk.web.dto.BulkJobSummaryResponse;
import com.pawelec97.catalog.common.ValidationException;
import com.pawelec97.catalog.product.web.mapper.AttributeValueMapper;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

/** Zmiana masowa: żądanie → komenda, wyniki serwisu → odpowiedzi API. */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, uses = AttributeValueMapper.class)
public interface BulkJobMapper {

    /** Wartość, która nie parsuje się jako liczba, to błąd pola {@code value}, jak inne błędy definicji (FR-004). */
    default BulkJobCommand toCommand(BulkJobRequest request) {
        try {
            return toCommandParsingValue(request);
        } catch (NumberFormatException e) {
            throw ValidationException.of("value", "WRONG_TYPE");
        }
    }

    /** @throws NumberFormatException gdy {@code value.number} nie jest liczbą dziesiętną */
    @Mapping(target = "clear", expression = "java(Boolean.TRUE.equals(request.clear()))")
    @Mapping(target = "productIds", source = "selection.productIds")
    @Mapping(target = "filter", source = "selection.filter")
    BulkJobCommand toCommandParsingValue(BulkJobRequest request);

    BulkJobAcceptedResponse toResponse(BulkJobAccepted accepted);

    BulkJobReportResponse toResponse(BulkJobReport report);

    List<BulkJobSummaryResponse> toResponse(List<BulkJobSummary> summaries);
}
