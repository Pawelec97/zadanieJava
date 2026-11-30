package com.pawelec97.catalog.product.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pawelec97.catalog.TestcontainersConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * API formularza produktu (spec 003, contracts/api.md) przez HTTP. Bez transakcji testowej — zapisy są
 * prawdziwie zatwierdzane (potrzebne m.in. do testu wyścigu); dane od id 950 000 sprzątane po każdym teście.
 *
 * <pre>
 * Root (950001)                  AUTHOR_F tekst, wymagany;  COLOR_F tak/nie, opcjonalny
 * ├── LeafA (950002, liść)       PAGES_F liczba, wymagany;  PUB_F słownik, opcjonalny
 * └── LeafB (950003, liść)       SERIES_F tekst, wymagany
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductApiIT {

    static final long LEAF_A = 950_002;
    static final long LEAF_B = 950_003;
    static final String EAN = "5901234123457";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @BeforeEach
    void fixture() {
        cleanup();
        jdbc.update("INSERT INTO dictionary (id, name) VALUES (950001, 'Wydawcy API')");
        jdbc.update("INSERT INTO dictionary_value (id, dictionary_id, value, normalized_value) VALUES (950001, 950001, 'Znak', 'znak')");
        jdbc.update("""
                INSERT INTO category (id, parent_id, name, path, full_name_path, is_leaf) VALUES
                  (950001, NULL, 'Root', '/950001/', 'Root', false),
                  (950002, 950001, 'LeafA', '/950001/950002/', 'Root > LeafA', true),
                  (950003, 950001, 'LeafB', '/950001/950003/', 'Root > LeafB', true)
                """);
        jdbc.update("""
                INSERT INTO attribute (id, code, name, type, multi_value, dictionary_id) VALUES
                  (950001, 'AUTHOR_F', 'Autor', 'TEXT', true, NULL),
                  (950002, 'PAGES_F', 'Liczba stron', 'NUMBER', false, NULL),
                  (950003, 'PUB_F', 'Wydawnictwo', 'DICTIONARY', false, 950001),
                  (950004, 'SERIES_F', 'Seria', 'TEXT', false, NULL),
                  (950005, 'COLOR_F', 'Kolorowa', 'BOOLEAN', false, NULL)
                """);
        jdbc.update("""
                INSERT INTO category_attribute (category_id, attribute_id, required) VALUES
                  (950001, 950001, true), (950001, 950005, false),
                  (950002, 950002, true), (950002, 950003, false),
                  (950003, 950004, true)
                """);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM product WHERE category_id BETWEEN 950000 AND 950999 OR ean = ?", EAN);
        jdbc.update("DELETE FROM category_attribute WHERE category_id BETWEEN 950000 AND 950999");
        jdbc.update("DELETE FROM attribute WHERE id BETWEEN 950000 AND 950999");
        jdbc.update("DELETE FROM category WHERE id BETWEEN 950000 AND 950999");
        jdbc.update("DELETE FROM dictionary_value WHERE dictionary_id BETWEEN 950000 AND 950999");
        jdbc.update("DELETE FROM dictionary WHERE id BETWEEN 950000 AND 950999");
    }

    // --- Fundamenty: odczyt, utworzenie, edycja, błędy ---

    @Test
    void createsProductAndReadsItBackWithLabelsAndDecimalText() throws Exception {
        JsonNode created = body(create(draftLeafA()).andExpect(status().isCreated()));

        JsonNode read = body(mvc.perform(get("/api/products/" + created.get("id").asLong())).andExpect(status().isOk()));
        assertThat(read.get("version").asLong()).isZero();
        assertThat(read.get("categoryPath").asText()).isEqualTo("Root > LeafA");
        assertThat(read.get("requiredFilled").asInt()).isEqualTo(2);
        assertThat(read.get("requiredTotal").asInt()).isEqualTo(2);
        assertThat(valuesOf(read, 950_002).get(0).get("number").asText()).isEqualTo("12.5");   // "12.50" → "12.5"
        assertThat(valuesOf(read, 950_003).get(0).get("label").asText()).isEqualTo("Znak");
        assertThat(valuesOf(read, 950_005).get(0).get("bool").asBoolean()).isFalse();
        assertThat(valuesOf(read, 950_001)).hasSize(2);   // wielowartościowy
    }

    @Test
    void updateWithCurrentVersionBumpsVersion() throws Exception {
        JsonNode created = body(create(draftLeafA()));
        long id = created.get("id").asLong();

        JsonNode updated = body(update(id, """
                {"version": 0, "ean": "%s", "name": "Po edycji", "categoryId": %d, "status": "ACTIVE",
                 "attributes": {"950001": [{"text": "Kowalski"}], "950002": [{"number": "100"}]}}
                """.formatted(EAN, LEAF_A)).andExpect(status().isOk()));

        assertThat(updated.get("version").asLong()).isEqualTo(1);
        assertThat(updated.get("name").asText()).isEqualTo("Po edycji");
        assertThat(updated.get("status").asText()).isEqualTo("ACTIVE");
    }

    @Test
    void rejectsInvalidSaveWithPerFieldErrors() throws Exception {
        create("""
                {"ean": "5901234123458", "name": "", "categoryId": %d, "status": "ACTIVE",
                 "attributes": {"950001": [{"text": "Kowalski"}]}}
                """.formatted(LEAF_A))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.ean").value("INVALID"))
                .andExpect(jsonPath("$.errors.name").value("REQUIRED"))
                .andExpect(jsonPath("$.errors['attributes.PAGES_F']").value("REQUIRED_FOR_ACTIVE"));
    }

    @Test
    void rejectsDuplicateEan() throws Exception {
        create(draftLeafA()).andExpect(status().isCreated());

        create(draftLeafA())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.ean").value("DUPLICATE"));
    }

    @Test
    void staleVersionIsConflict() throws Exception {
        long id = body(create(draftLeafA())).get("id").asLong();
        update(id, saveJson(0, "Pierwsza zmiana")).andExpect(status().isOk());

        update(id, saveJson(0, "Druga zmiana na starej wersji"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"));

        JsonNode current = body(mvc.perform(get("/api/products/" + id)));
        assertThat(current.get("name").asText()).isEqualTo("Pierwsza zmiana");
    }

    @Test
    void unknownProductIsNotFound() throws Exception {
        mvc.perform(get("/api/products/999999999")).andExpect(status().isNotFound());
        update(999_999_999, saveJson(0, "x")).andExpect(status().isNotFound());
    }

    @Test
    void categoryAttributesGroupedByOriginFromRootThenRequiredFirst() throws Exception {
        JsonNode fields = body(mvc.perform(get("/api/categories/" + LEAF_A + "/attributes")).andExpect(status().isOk()));

        assertThat(fields.findValuesAsText("code")).containsExactly("AUTHOR_F", "COLOR_F", "PAGES_F", "PUB_F");
        assertThat(fields.findValuesAsText("originCategoryName")).containsExactly("Root", "Root", "LeafA", "LeafA");
        assertThat(fields.get(0).has("originLevel")).isFalse();
        mvc.perform(get("/api/categories/999999999/attributes")).andExpect(status().isNotFound());
    }

    // --- US3: wyścig dwóch zapisów z tą samą wersją ---

    @Test
    void concurrentSavesWithSameVersionLetExactlyOneWin() throws Exception {
        long id = body(create(draftLeafA())).get("id").asLong();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (String name : List.of("Zapis A", "Zapis B")) {
                results.add(pool.submit(() -> {
                    start.await();
                    return update(id, saveJson(0, name)).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }

            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
            JsonNode current = body(mvc.perform(get("/api/products/" + id)));
            assertThat(current.get("version").asLong()).isEqualTo(1);   // tylko jeden zapis przeszedł
            assertThat(current.get("name").asText()).isIn("Zapis A", "Zapis B");
        } finally {
            pool.shutdownNow();
        }
    }

    // --- US4: zmiana kategorii (decyzje 4 i 5) ---

    @Test
    void categoryChangeDropsValuesOutsideNewCategoryAndKeepsCommonOnes() throws Exception {
        long id = body(create(draftLeafA())).get("id").asLong();

        JsonNode moved = body(update(id, """
                {"version": 0, "ean": "%s", "name": "Przeniesiony", "categoryId": %d, "status": "DRAFT",
                 "attributes": {"950001": [{"text": "Kowalski"}], "950005": [{"bool": false}], "950004": [{"text": "Seria X"}]}}
                """.formatted(EAN, LEAF_B)).andExpect(status().isOk()));

        assertThat(moved.get("categoryPath").asText()).isEqualTo("Root > LeafB");
        assertThat(moved.get("attributes").findValuesAsText("attributeId"))
                .containsExactlyInAnyOrder("950001", "950004", "950005");   // PAGES_F i PUB_F (tylko LeafA) usunięte
        assertThat(jdbc.queryForObject("SELECT count(*) FROM product_attribute_value WHERE product_id = ? AND attribute_id IN (950002, 950003)",
                Long.class, id)).isZero();
    }

    @Test
    void activeProductNeedsCompleteNewCategoryOrExplicitDraft() throws Exception {
        long id = body(create(draftLeafA().replace("\"DRAFT\"", "\"ACTIVE\""))).get("id").asLong();
        String moveTemplate = """
                {"version": 0, "ean": "%s", "name": "Przeniesiony", "categoryId": %d, "status": "%s",
                 "attributes": {"950001": [{"text": "Kowalski"}]}}
                """;

        update(id, moveTemplate.formatted(EAN, LEAF_B, "ACTIVE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['attributes.SERIES_F']").value("REQUIRED_FOR_ACTIVE"));
        JsonNode unchanged = body(mvc.perform(get("/api/products/" + id)));
        assertThat(unchanged.get("categoryPath").asText()).isEqualTo("Root > LeafA");   // nic się nie zmieniło

        JsonNode draft = body(update(id, moveTemplate.formatted(EAN, LEAF_B, "DRAFT")).andExpect(status().isOk()));
        assertThat(draft.get("status").asText()).isEqualTo("DRAFT");   // świadoma decyzja użytkownika, nie systemu
        assertThat(draft.get("requiredFilled").asInt()).isEqualTo(1);
        assertThat(draft.get("requiredTotal").asInt()).isEqualTo(2);
    }

    @Test
    void attributeOutsideNewCategoryIsRejected() throws Exception {
        long id = body(create(draftLeafA())).get("id").asLong();

        update(id, """
                {"version": 0, "ean": "%s", "name": "X", "categoryId": %d, "status": "DRAFT",
                 "attributes": {"950002": [{"number": "10"}]}}
                """.formatted(EAN, LEAF_B))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['attributes.950002']").value("ATTRIBUTE_NOT_IN_CATEGORY"));
    }

    // --- US5: dodanie wartości słownika z formularza ---

    @Test
    void addsNewDictionaryValueOrReturnsExistingOneAfterNormalization() throws Exception {
        JsonNode created = body(addValue(950_003, "Rebis").andExpect(status().isCreated()));
        assertThat(created.get("created").asBoolean()).isTrue();

        JsonNode again = body(addValue(950_003, "  rebis ").andExpect(status().isOk()));
        assertThat(again.get("id").asLong()).isEqualTo(created.get("id").asLong());
        assertThat(again.get("created").asBoolean()).isFalse();
        assertThat(again.get("value").asText()).isEqualTo("Rebis");   // postać z pierwszego dodania

        JsonNode existing = body(addValue(950_003, " ZNAK").andExpect(status().isOk()));
        assertThat(existing.get("id").asLong()).isEqualTo(950_001);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM dictionary_value WHERE dictionary_id = 950001", Long.class))
                .isEqualTo(2);
    }

    @Test
    void addingValueRejectsBlankAndNonDictionaryAttribute() throws Exception {
        addValue(950_003, "   ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.value").value("REQUIRED"));
        addValue(950_001, "x").andExpect(status().isBadRequest());   // AUTHOR_F to atrybut tekstowy
        addValue(999_999_999, "x").andExpect(status().isNotFound());
    }

    private ResultActions addValue(long attributeId, String value) throws Exception {
        return mvc.perform(post("/api/attributes/" + attributeId + "/values").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("value", value))));
    }

    // --- pomocnicze ---

    private String draftLeafA() {
        return """
                {"ean": "%s", "name": "Książka", "categoryId": %d, "status": "DRAFT",
                 "attributes": {"950001": [{"text": "Kowalski"}, {"text": "Nowak"}], "950002": [{"number": "12.50"}],
                                "950003": [{"dictValueId": 950001}], "950005": [{"bool": false}]}}
                """.formatted(EAN, LEAF_A);
    }

    private String saveJson(long version, String name) {
        return """
                {"version": %d, "ean": "%s", "name": "%s", "categoryId": %d, "status": "DRAFT",
                 "attributes": {"950001": [{"text": "Kowalski"}]}}
                """.formatted(version, EAN, name, LEAF_A);
    }

    private ResultActions create(String body) throws Exception {
        return mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions update(long id, String body) throws Exception {
        return mvc.perform(put("/api/products/" + id).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static JsonNode valuesOf(JsonNode product, long attributeId) {
        for (JsonNode attribute : product.get("attributes")) {
            if (attribute.get("attributeId").asLong() == attributeId) {
                return attribute.get("values");
            }
        }
        throw new AssertionError("No values for attribute " + attributeId);
    }
}
