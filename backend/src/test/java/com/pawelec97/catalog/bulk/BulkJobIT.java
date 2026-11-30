package com.pawelec97.catalog.bulk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pawelec97.catalog.TestcontainersConfiguration;
import com.pawelec97.catalog.bulk.service.BulkJobWorker;
import com.pawelec97.catalog.product.domain.Ean13;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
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
 * Zmiana masowa (spec 004) przez API i jeden przebieg workera wołany wprost (poller w testach wyłączony).
 * Produkty zakładane przez API formularza — ta sama ścieżka zapisu co w aplikacji. Dane od id 960 000.
 *
 * <pre>
 * Root (960001)                AUTHOR_B tekst, wielowartościowy, wymagany
 * ├── LeafA (960002, liść)     PAGES_B liczba, wymagany;  PUB_B słownik (Znak, Iskry), opcjonalny
 * └── LeafB (960003, liść)     SERIES_B tekst, wymagany
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BulkJobIT {

    static final long ROOT = 960_001;
    static final long LEAF_A = 960_002;
    static final long LEAF_B = 960_003;
    static final long AUTHOR = 960_001;
    static final long PUB = 960_002;
    static final long SERIES = 960_003;
    static final long PAGES = 960_004;
    static final long ZNAK = 960_001;
    static final long FOREIGN_VALUE = 960_003;   // wartość z innego słownika

    static final AtomicInteger EANS = new AtomicInteger();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @Autowired
    BulkJobWorker worker;

    @BeforeEach
    void fixture() {
        cleanup();
        jdbc.update("INSERT INTO dictionary (id, name) VALUES (960001, 'Wydawcy bulk'), (960002, 'Inny bulk')");
        jdbc.update("""
                INSERT INTO dictionary_value (id, dictionary_id, value, normalized_value) VALUES
                  (960001, 960001, 'Znak', 'znak'), (960002, 960001, 'Iskry', 'iskry'), (960003, 960002, 'Obcy', 'obcy')
                """);
        jdbc.update("""
                INSERT INTO category (id, parent_id, name, path, full_name_path, is_leaf) VALUES
                  (960001, NULL, 'Root', '/960001/', 'Root', false),
                  (960002, 960001, 'LeafA', '/960001/960002/', 'Root > LeafA', true),
                  (960003, 960001, 'LeafB', '/960001/960003/', 'Root > LeafB', true)
                """);
        jdbc.update("""
                INSERT INTO attribute (id, code, name, type, multi_value, dictionary_id) VALUES
                  (960001, 'AUTHOR_B', 'Autor', 'TEXT', true, NULL),
                  (960002, 'PUB_B', 'Wydawnictwo', 'DICTIONARY', false, 960001),
                  (960003, 'SERIES_B', 'Seria', 'TEXT', false, NULL),
                  (960004, 'PAGES_B', 'Liczba stron', 'NUMBER', false, NULL)
                """);
        jdbc.update("""
                INSERT INTO category_attribute (category_id, attribute_id, required) VALUES
                  (960001, 960001, true),
                  (960002, 960004, true), (960002, 960002, false),
                  (960003, 960003, true)
                """);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM bulk_job WHERE attribute_id BETWEEN 960000 AND 960999");
        jdbc.update("DELETE FROM product WHERE category_id BETWEEN 960000 AND 960999");
        jdbc.update("DELETE FROM category_attribute WHERE category_id BETWEEN 960000 AND 960999");
        jdbc.update("DELETE FROM attribute WHERE id BETWEEN 960000 AND 960999");
        jdbc.update("DELETE FROM category WHERE id BETWEEN 960000 AND 960999");
        jdbc.update("DELETE FROM dictionary_value WHERE dictionary_id BETWEEN 960000 AND 960999");
        jdbc.update("DELETE FROM dictionary WHERE id BETWEEN 960000 AND 960999");
    }

    // --- US1: wszystkie spełniające filtry, snapshot, raport ---

    @Test
    void filterOperationChangesProductsAndBumpsVersions() throws Exception {
        long first = leafA("ACTIVE", "[{\"text\": \"Kowalski\"}]", "100");
        long second = leafA("DRAFT", "[{\"text\": \"Nowak\"}]", null);
        long versionBefore = version(first);

        JsonNode accepted = body(start("""
                {"attributeId": %d, "value": {"dictValueId": %d}, "selection": {"filter": "categoryId=%d&sort=name&page=2"}}
                """.formatted(PUB, ZNAK, LEAF_A)).andExpect(status().isAccepted()));
        assertThat(accepted.get("status").asText()).isEqualTo("PENDING");
        assertThat(accepted.get("total").asInt()).isEqualTo(2);   // stronicowanie i sortowanie nie zawężają zbioru

        JsonNode report = runAndReport(accepted.get("id").asLong());
        assertThat(report.get("status").asText()).isEqualTo("DONE");
        assertThat(report.get("changed").asInt()).isEqualTo(2);
        assertThat(report.get("processed").asInt()).isEqualTo(2);
        assertThat(report.get("value").get("label").asText()).isEqualTo("Znak");
        assertThat(report.get("attributeName").asText()).isEqualTo("Wydawnictwo");
        assertThat(report.get("finishedAt").isNull()).isFalse();
        assertThat(dictValues(first, PUB)).containsExactly(ZNAK);
        assertThat(dictValues(second, PUB)).containsExactly(ZNAK);
        assertThat(version(first)).isEqualTo(versionBefore + 1);
    }

    @Test
    void productAddedAfterStartIsNotChanged() throws Exception {
        leafA("DRAFT", "[{\"text\": \"Kowalski\"}]", null);
        long jobId = body(start("""
                {"attributeId": %d, "value": {"dictValueId": %d}, "selection": {"filter": "categoryId=%d"}}
                """.formatted(PUB, ZNAK, LEAF_A))).get("id").asLong();

        long late = leafA("DRAFT", "[{\"text\": \"Spóźniony\"}]", null);
        JsonNode report = runAndReport(jobId);

        assertThat(report.get("total").asInt()).isEqualTo(1);
        assertThat(dictValues(late, PUB)).isEmpty();   // zbiór ustalony przy starcie (FR-006)
    }

    @Test
    void rejectsInvalidDefinitionBeforeStart() throws Exception {
        long product = leafA("DRAFT", "[{\"text\": \"Kowalski\"}]", null);

        start("""
                {"attributeId": 999999999, "value": {"text": "x"}, "selection": {"productIds": [%d]}}
                """.formatted(product))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.attributeId").value("NOT_FOUND"));
        start("""
                {"attributeId": %d, "value": {"text": "Znak"}, "selection": {"productIds": [%d]}}
                """.formatted(PUB, product))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.value").value("WRONG_TYPE"));
        start("""
                {"attributeId": %d, "value": {"dictValueId": %d}, "selection": {"productIds": [%d]}}
                """.formatted(PUB, FOREIGN_VALUE, product))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.value").value("DICTIONARY_VALUE_NOT_ALLOWED"));
        start("""
                {"attributeId": %d, "value": {"number": "1,5"}, "selection": {"productIds": [%d]}}
                """.formatted(PAGES, product))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.value").value("WRONG_TYPE"));
        start("""
                {"attributeId": %d, "selection": {"productIds": [%d]}}
                """.formatted(PAGES, product))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.value").value("REQUIRED"));
        start("""
                {"attributeId": %d, "clear": true, "selection": {"productIds": []}}
                """.formatted(PAGES))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.selection").value("EMPTY"));
        start("""
                {"attributeId": %d, "clear": true, "selection": {"filter": "categoryId=%d&status=ACTIVE"}}
                """.formatted(PAGES, LEAF_B))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.selection").value("EMPTY"));
        start("""
                {"attributeId": %d, "clear": true, "selection": {"filter": "q=ab"}}
                """.formatted(PAGES))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.q").value("MIN_LENGTH_3"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM bulk_job WHERE attribute_id BETWEEN 960000 AND 960999",
                Long.class)).isZero();
    }

    @Test
    void runningJobIsInterruptedOnRestartWithResultsKept() throws Exception {
        long product = leafA("DRAFT", "[{\"text\": \"Kowalski\"}]", null);
        long jobId = body(start("""
                {"attributeId": %d, "clear": true, "selection": {"productIds": [%d]}}
                """.formatted(PUB, product))).get("id").asLong();
        jdbc.update("UPDATE bulk_job SET status = 'RUNNING', started_at = now() WHERE id = ?", jobId);

        worker.interruptRunning();

        JsonNode report = body(mvc.perform(get("/api/bulk-jobs/" + jobId)).andExpect(status().isOk()));
        assertThat(report.get("status").asText()).isEqualTo("INTERRUPTED");
        assertThat(report.get("processed").asInt()).isZero();
        assertThat(worker.runOnce()).isFalse();   // przerwana nie jest podejmowana ponownie
    }

    @Test
    void unknownJobIsNotFoundAndRecentListsNewestFirst() throws Exception {
        mvc.perform(get("/api/bulk-jobs/999999999")).andExpect(status().isNotFound());

        long product = leafA("DRAFT", "[{\"text\": \"Kowalski\"}]", null);
        String clear = """
                {"attributeId": %d, "clear": true, "selection": {"productIds": [%d]}}
                """.formatted(PUB, product);
        long older = body(start(clear)).get("id").asLong();
        long newer = body(start(clear)).get("id").asLong();

        JsonNode recent = body(mvc.perform(get("/api/bulk-jobs?limit=2")).andExpect(status().isOk()));
        assertThat(recent.findValuesAsText("id")).containsExactly(String.valueOf(newer), String.valueOf(older));
        assertThat(recent.get(0).get("status").asText()).isEqualTo("PENDING");
    }

    // --- US2: reguły produktu ---

    @Test
    void attributeOutsideCategoryIsSkippedWithReason() throws Exception {
        long inA = leafA("ACTIVE", "[{\"text\": \"Kowalski\"}]", "100");
        long inB = leafB("ACTIVE", "[{\"text\": \"Kowalski\"}]", "Seria X");
        long versionOfB = version(inB);

        JsonNode report = runAndReport(body(start("""
                {"attributeId": %d, "value": {"dictValueId": %d}, "selection": {"filter": "categoryId=%d"}}
                """.formatted(PUB, ZNAK, ROOT))).get("id").asLong());

        assertThat(report.get("changed").asInt()).isEqualTo(1);
        assertThat(report.get("skipped").asInt()).isEqualTo(1);
        JsonNode reason = report.get("reasons").get(0);
        assertThat(reason.get("result").asText()).isEqualTo("SKIPPED");
        assertThat(reason.get("reason").asText()).isEqualTo("ATTRIBUTE_NOT_IN_CATEGORY");
        assertThat(reason.get("count").asInt()).isEqualTo(1);
        assertThat(reason.get("examples").get(0).get("id").asLong()).isEqualTo(inB);
        assertThat(dictValues(inA, PUB)).containsExactly(ZNAK);
        assertThat(version(inB)).isEqualTo(versionOfB);   // pominięty — nietknięty
    }

    @Test
    void clearingRequiredSkipsActiveAndClearsDraft() throws Exception {
        long activeA = leafA("ACTIVE", "[{\"text\": \"Kowalski\"}]", "100");
        long activeB = leafB("ACTIVE", "[{\"text\": \"Nowak\"}]", "Seria X");
        long draft = leafA("DRAFT", "[{\"text\": \"Wiśniewska\"}]", "50");

        JsonNode report = runAndReport(body(start("""
                {"attributeId": %d, "clear": true, "selection": {"filter": "categoryId=%d"}}
                """.formatted(AUTHOR, ROOT))).get("id").asLong());

        assertThat(report.get("total").asInt()).isEqualTo(3);
        assertThat(report.get("changed").asInt()).isEqualTo(1);
        assertThat(report.get("skipped").asInt()).isEqualTo(2);
        assertThat(report.get("changed").asInt() + report.get("skipped").asInt() + report.get("failed").asInt())
                .isEqualTo(report.get("total").asInt());
        JsonNode reason = report.get("reasons").get(0);
        assertThat(reason.get("reason").asText()).isEqualTo("REQUIRED_FOR_ACTIVE");
        assertThat(reason.get("count").asInt()).isEqualTo(2);
        assertThat(reason.get("examples").findValuesAsText("id"))
                .containsExactlyInAnyOrder(String.valueOf(activeA), String.valueOf(activeB));

        assertThat(texts(activeA, AUTHOR)).containsExactly("Kowalski");   // ACTIVE z poprzednią wartością
        assertThat(statusOf(activeA)).isEqualTo("ACTIVE");
        assertThat(texts(draft, AUTHOR)).isEmpty();
        assertThat(activeWithoutAuthor()).isZero();   // niezmiennik ACTIVE (SC-004)
    }

    @Test
    void multiValueIsReplacedNotAppended() throws Exception {
        long product = leafA("DRAFT", "[{\"text\": \"Kowalski\"}, {\"text\": \"Nowak\"}]", null);

        runAndReport(body(start("""
                {"attributeId": %d, "value": {"text": "Wiśniewska"}, "selection": {"productIds": [%d]}}
                """.formatted(AUTHOR, product))).get("id").asLong());

        assertThat(texts(product, AUTHOR)).containsExactly("Wiśniewska");
    }

    @Test
    void fillingLastRequiredCompletesDraftWithoutChangingStatus() throws Exception {
        long product = leafA("DRAFT", "[{\"text\": \"Kowalski\"}]", null);
        assertThat(completeness(product)).isEqualTo("1/2");

        runAndReport(body(start("""
                {"attributeId": %d, "value": {"number": "320"}, "selection": {"productIds": [%d]}}
                """.formatted(PAGES, product))).get("id").asLong());

        assertThat(completeness(product)).isEqualTo("2/2");
        assertThat(statusOf(product)).isEqualTo("DRAFT");
    }

    @Test
    void formOpenedBeforeOperationGetsConflict() throws Exception {
        long product = leafA("DRAFT", "[{\"text\": \"Kowalski\"}]", null);
        long versionSeenByForm = version(product);

        runAndReport(body(start("""
                {"attributeId": %d, "value": {"dictValueId": %d}, "selection": {"productIds": [%d]}}
                """.formatted(PUB, ZNAK, product))).get("id").asLong());

        mvc.perform(put("/api/products/" + product).contentType(MediaType.APPLICATION_JSON).content("""
                        {"version": %d, "ean": "%s", "name": "Z formularza", "categoryId": %d, "status": "DRAFT",
                         "attributes": {"%d": [{"text": "Kowalski"}]}}
                        """.formatted(versionSeenByForm, ean(product), LEAF_A, AUTHOR)))
                .andExpect(status().isConflict());
        assertThat(dictValues(product, PUB)).containsExactly(ZNAK);   // zmiana masowa nie nadpisana
    }

    // --- US3: ręczny wybór ---

    @Test
    void manualSelectionChangesExactlyChosenProducts() throws Exception {
        List<Long> chosen = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            chosen.add(leafA("DRAFT", "[{\"text\": \"Autor " + i + "\"}]", null));
        }
        long other = leafA("DRAFT", "[{\"text\": \"Inny\"}]", null);

        JsonNode accepted = body(start("""
                {"attributeId": %d, "value": {"dictValueId": %d}, "selection": {"productIds": [%d, %d, %d, %d, 999999999]}}
                """.formatted(PUB, ZNAK, chosen.get(0), chosen.get(1), chosen.get(2), chosen.get(0))));
        assertThat(accepted.get("total").asInt()).isEqualTo(3);   // nieistniejący pominięty, powtórzenie raz

        JsonNode report = runAndReport(accepted.get("id").asLong());
        assertThat(report.get("selection").asText()).isEqualTo("MANUAL");
        assertThat(report.get("changed").asInt()).isEqualTo(3);
        for (long id : chosen) {
            assertThat(dictValues(id, PUB)).containsExactly(ZNAK);
        }
        assertThat(dictValues(other, PUB)).isEmpty();
    }

    // --- Pomocnicze ---

    private ResultActions start(String body) throws Exception {
        return mvc.perform(post("/api/bulk-jobs").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode runAndReport(long jobId) throws Exception {
        while (worker.runOnce()) {
            // wszystkie oczekujące
        }
        return body(mvc.perform(get("/api/bulk-jobs/" + jobId)).andExpect(status().isOk()));
    }

    private long leafA(String status, String authors, String pages) throws Exception {
        String attributes = "\"%d\": %s".formatted(AUTHOR, authors)
                + (pages == null ? "" : ", \"%d\": [{\"number\": \"%s\"}]".formatted(PAGES, pages));
        return create(LEAF_A, status, attributes);
    }

    private long leafB(String status, String authors, String series) throws Exception {
        return create(LEAF_B, status, "\"%d\": %s, \"%d\": [{\"text\": \"%s\"}]".formatted(AUTHOR, authors, SERIES, series));
    }

    private long create(long categoryId, String status, String attributes) throws Exception {
        String first12 = "296%09d".formatted(EANS.incrementAndGet());
        String ean = first12 + Ean13.checkDigit(first12);
        JsonNode created = body(mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content("""
                        {"ean": "%s", "name": "Produkt %s", "categoryId": %d, "status": "%s", "attributes": {%s}}
                        """.formatted(ean, ean, categoryId, status, attributes)))
                .andExpect(status().isCreated()));
        return created.get("id").asLong();
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private long version(long product) {
        return jdbc.queryForObject("SELECT version FROM product WHERE id = ?", Long.class, product);
    }

    private String statusOf(long product) {
        return jdbc.queryForObject("SELECT status FROM product WHERE id = ?", String.class, product);
    }

    private String ean(long product) {
        return jdbc.queryForObject("SELECT ean FROM product WHERE id = ?", String.class, product);
    }

    private String completeness(long product) {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT required_filled, required_total FROM product WHERE id = ?", product);
        return row.get("required_filled") + "/" + row.get("required_total");
    }

    private List<Long> dictValues(long product, long attribute) {
        return jdbc.queryForList("SELECT dict_value_id FROM product_attribute_value WHERE product_id = ? AND attribute_id = ?",
                Long.class, product, attribute);
    }

    private List<String> texts(long product, long attribute) {
        return jdbc.queryForList("SELECT value_text FROM product_attribute_value WHERE product_id = ? AND attribute_id = ? ORDER BY id",
                String.class, product, attribute);
    }

    private long activeWithoutAuthor() {
        return jdbc.queryForObject("""
                SELECT count(*) FROM product p
                WHERE p.category_id BETWEEN 960000 AND 960999 AND p.status = 'ACTIVE'
                  AND NOT EXISTS (SELECT 1 FROM product_attribute_value v WHERE v.product_id = p.id AND v.attribute_id = ?)
                """, Long.class, AUTHOR);
    }
}
