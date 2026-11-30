package com.pawelec97.catalog.dictionary.repository;

import com.pawelec97.catalog.dictionary.DictionaryValue;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DictionaryValueRepository extends JpaRepository<DictionaryValue, Long> {

    @Query("""
            SELECT new com.pawelec97.catalog.dictionary.repository.ValueInDictionary(v.id, v.dictionary.id)
            FROM DictionaryValue v WHERE v.id IN :valueIds
            """)
    List<ValueInDictionary> findDictionaries(Collection<Long> valueIds);

    /** valueId → dictionaryId jednym zapytaniem; nieistniejących wartości w mapie nie ma. */
    default Map<Long, Long> dictionaryIdsOf(Collection<Long> valueIds) {
        if (valueIds.isEmpty()) {
            return Map.of();
        }
        return findDictionaries(valueIds).stream()
                .collect(Collectors.toMap(ValueInDictionary::valueId, ValueInDictionary::dictionaryId));
    }
}
