package com.pawelec97.catalog.category.web.mapper;

import com.pawelec97.catalog.category.domain.Category;
import com.pawelec97.catalog.category.service.AttributeField;
import com.pawelec97.catalog.category.web.dto.AttributeFieldResponse;
import com.pawelec97.catalog.category.web.dto.CategoryResponse;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface CategoryMapper {

    CategoryResponse toResponse(Category category);

    List<CategoryResponse> toCategoryResponses(List<Category> categories);

    AttributeFieldResponse toResponse(AttributeField field);

    List<AttributeFieldResponse> toFieldResponses(List<AttributeField> fields);
}
