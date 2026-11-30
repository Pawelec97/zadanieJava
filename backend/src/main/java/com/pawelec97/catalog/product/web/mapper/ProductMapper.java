package com.pawelec97.catalog.product.web.mapper;

import com.pawelec97.catalog.product.repository.ProductDetails;
import com.pawelec97.catalog.product.repository.ProductPage;
import com.pawelec97.catalog.product.service.ProductCommand;
import com.pawelec97.catalog.product.web.dto.ProductDetailsResponse;
import com.pawelec97.catalog.product.web.dto.ProductPageResponse;
import com.pawelec97.catalog.product.web.dto.ProductSaveRequest;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

/** Produkt: żądanie → komenda zapisu, wyniki odczytu → odpowiedzi API. */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, uses = AttributeValueMapper.class)
public interface ProductMapper {

    /** {@code id == null} — nowy produkt; przy edycji id z adresu, wersja z treści żądania. */
    @Mapping(target = "id", source = "id")
    @Mapping(target = "values", source = "request.attributes")
    ProductCommand toCommand(Long id, ProductSaveRequest request);

    ProductDetailsResponse toResponse(ProductDetails details);

    ProductPageResponse toResponse(ProductPage page);
}
