package com.pawelec97.catalog.attribute.web.mapper;

import com.pawelec97.catalog.attribute.domain.Attribute;
import com.pawelec97.catalog.attribute.web.dto.AddedValueResponse;
import com.pawelec97.catalog.attribute.web.dto.AttributeResponse;
import com.pawelec97.catalog.attribute.web.dto.DictionaryValueResponse;
import com.pawelec97.catalog.dictionary.repository.DictionaryValueOption;
import com.pawelec97.catalog.dictionary.service.DictionaryValueRef;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface AttributeMapper {

    @Mapping(target = "dictionaryId", source = "dictionary.id")
    AttributeResponse toResponse(Attribute attribute);

    List<AttributeResponse> toAttributeResponses(List<Attribute> attributes);

    DictionaryValueResponse toResponse(DictionaryValueOption value);

    List<DictionaryValueResponse> toValueResponses(List<DictionaryValueOption> values);

    AddedValueResponse toResponse(DictionaryValueRef added);
}
