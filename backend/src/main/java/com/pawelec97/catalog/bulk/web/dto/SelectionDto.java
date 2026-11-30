package com.pawelec97.catalog.bulk.web.dto;

import java.util.List;

/** Dokładnie jedno: ręcznie wybrane id albo kryteria listy jako query string (jak w adresie listy 002). */
public record SelectionDto(List<Long> productIds, String filter) {
}
