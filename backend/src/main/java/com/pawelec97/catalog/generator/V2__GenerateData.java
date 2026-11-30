package com.pawelec97.catalog.generator;

import com.pawelec97.catalog.generator.AttributeGenerator.CatalogDefinition;
import com.pawelec97.catalog.generator.AttributeGenerator.GenAssignment;
import com.pawelec97.catalog.generator.AttributeGenerator.GenAttribute;
import com.pawelec97.catalog.generator.AttributeGenerator.GenDictValue;
import com.pawelec97.catalog.generator.AttributeGenerator.GenDictionary;
import com.pawelec97.catalog.generator.CategoryTreeGenerator.GenCategory;
import com.pawelec97.catalog.generator.ProductGenerator.GeneratedProduct;
import com.pawelec97.catalog.product.domain.AttributeValue;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Generator danych jako migracja Flyway (research R3, decyzja D2):
 * <ul>
 *   <li>wykona się raz — Flyway zapisuje ją w {@code flyway_schema_history};</li>
 *   <li>serwer HTTP startuje dopiero po migracjach → gotowość po załadowaniu (FR-020a);</li>
 *   <li>działa w transakcji — przerwanie = rollback, następny start ładuje od nowa.</li>
 * </ul>
 * Bean Springa — Spring Boot rejestruje go w Flyway, a rozmiar danych bierze z {@link GeneratorProperties}.
 */
@Component
public class V2__GenerateData extends BaseJavaMigration {

    private static final Logger log = LoggerFactory.getLogger(V2__GenerateData.class);
    private static final int PROGRESS_EVERY = 20_000;

    private final GeneratorProperties properties;

    public V2__GenerateData(GeneratorProperties properties) {
        this.properties = properties;
    }

    @Override
    public void migrate(Context context) throws Exception {
        long started = System.nanoTime();
        Connection connection = context.getConnection();
        Random random = new Random(properties.seed());
        NameGenerator names = new NameGenerator(random);

        List<GenCategory> categories = new CategoryTreeGenerator(random, names).generate(properties.categories());
        CatalogDefinition definition = new AttributeGenerator(random, names)
                .generate(categories, properties.attributes(), properties.dictionaryValues());

        writeCategories(connection, categories);
        writeDefinitions(connection, definition);
        ProductGenerator products = new ProductGenerator(properties.seed(), definition);
        writeProducts(connection, products);
        long values = writeValues(connection, products);

        try (Statement statement = connection.createStatement()) {
            // Pooled optimizer Hibernate: nextval zwróci max + 50 → nowe id za wygenerowanymi.
            for (String table : List.of("category", "dictionary", "dictionary_value", "attribute",
                    "product", "product_attribute_value")) {
                statement.execute("SELECT setval('%s_seq', (SELECT coalesce(max(id), 1) FROM %s))"
                        .formatted(table, table));
            }
        }
        log.info("Generator: done — {} categories, {} attributes, {} dictionary values, {} products, {} values in {} s",
                categories.size(), definition.attributes().size(), definition.dictValues().size(),
                properties.products(), values, (System.nanoTime() - started) / 1_000_000_000);
    }

    private void writeCategories(Connection connection, List<GenCategory> categories) throws SQLException {
        // Rodzic ma mniejsze id niż dziecko, więc FK jest spełniony w kolejności wierszy.
        try (CopyWriter copy = new CopyWriter(connection, "category",
                "id, parent_id, name, path, full_name_path, is_leaf")) {
            for (GenCategory c : categories) {
                copy.row(c.id(), c.parentId(), c.name(), c.path(), c.fullNamePath(), c.leaf());
            }
        }
        log.info("Generator: categories {}", categories.size());
    }

    private void writeDefinitions(Connection connection, CatalogDefinition definition) throws SQLException {
        try (CopyWriter copy = new CopyWriter(connection, "dictionary", "id, name")) {
            for (GenDictionary d : definition.dictionaries()) {
                copy.row(d.id(), d.name());
            }
        }
        try (CopyWriter copy = new CopyWriter(connection, "dictionary_value",
                "id, dictionary_id, value, normalized_value")) {
            for (GenDictValue v : definition.dictValues()) {
                copy.row(v.id(), v.dictionaryId(), v.value(), v.normalizedValue());
            }
        }
        try (CopyWriter copy = new CopyWriter(connection, "attribute",
                "id, code, name, type, multi_value, dictionary_id")) {
            for (GenAttribute a : definition.attributes()) {
                copy.row(a.id(), a.code(), a.name(), a.type(), a.multiValue(), a.dictionaryId());
            }
        }
        try (CopyWriter copy = new CopyWriter(connection, "category_attribute",
                "category_id, attribute_id, required")) {
            for (GenAssignment a : definition.assignments()) {
                copy.row(a.categoryId(), a.attributeId(), a.required());
            }
        }
        log.info("Generator: dictionaries {}, values {}, attributes {}, assignments {}",
                definition.dictionaries().size(), definition.dictValues().size(),
                definition.attributes().size(), definition.assignments().size());
    }

    /** Przebieg 1: wiersze produktów (wartości liczone tylko dla kompletności i odrzucane). */
    private void writeProducts(Connection connection, ProductGenerator generator) throws SQLException {
        try (CopyWriter copy = new CopyWriter(connection, "product",
                "id, ean, name, category_id, status, version, modified_at, required_filled, required_total")) {
            for (long id = 1; id <= properties.products(); id++) {
                GeneratedProduct p = generator.generate(id);
                copy.row(p.id(), p.ean(), p.name(), p.categoryId(), p.status(), 0,
                        p.modifiedAt(), p.completeness().filled(), p.completeness().total());
                if (id % PROGRESS_EVERY == 0) {
                    log.info("Generator: products {}/{}", id, properties.products());
                }
            }
        }
    }

    /** Przebieg 2: te same produkty (deterministycznie) → wiersze wartości. */
    private long writeValues(Connection connection, ProductGenerator generator) throws SQLException {
        long valueId = 0;
        try (CopyWriter copy = new CopyWriter(connection, "product_attribute_value",
                "id, product_id, attribute_id, value_text, value_num, value_bool, dict_value_id")) {
            for (long id = 1; id <= properties.products(); id++) {
                GeneratedProduct p = generator.generate(id);
                for (Map.Entry<Long, List<AttributeValue>> entry : p.values().entrySet()) {
                    for (AttributeValue v : entry.getValue()) {
                        copy.row(++valueId, p.id(), entry.getKey(), v.text(), v.number(), v.bool(), v.dictValueId());
                    }
                }
                if (id % PROGRESS_EVERY == 0) {
                    log.info("Generator: values for products {}/{} ({} rows)", id, properties.products(), valueId);
                }
            }
        }
        return valueId;
    }
}
