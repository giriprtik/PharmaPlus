package np.pharmaplus.catalog.internal;

import com.jayway.jsonpath.JsonPath;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;   // ← same import as CatalogMastersIntegrationTest
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Product aggregate over HTTP: rules, references, cross-product uniqueness, two-phase updates, search. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProductsIntegrationTest extends AbstractIntegrationTest {

    private static final String API = "/api/v1/catalog";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;

    private record Refs(long unitId, long categoryId, long manufacturerId, long genericA, long genericB) {
        Refs withUnit(long id) { return new Refs(id, categoryId, manufacturerId, genericA, genericB); }
        Refs withCategory(long id) { return new Refs(unitId, id, manufacturerId, genericA, genericB); }
    }

    @Test
    void createsAMedicineWithCompositionPacksAndNormalisedBarcodes() throws Exception {
        Refs r = refs();
        String code = code("P");
        String barcode = barcode();

        var created = post("/products", product(code, r, ingredient(r.genericA(), "500", "MG"), String.join(",",
                pack(null, "Tablet", 1, true, true, false),
                pack(null, "Strip", 10, false, false, true, barcode.substring(0, 3) + " " + barcode.substring(3)),
                pack(null, "Box", 100, false, false, false)), null));

        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat((List<?>) JsonPath.read(created.body(), "$.packs")).hasSize(3);
        assertThat(strings(created, "$.packs[?(@.name == 'Strip')].barcodes[0]")).containsExactly(barcode);
        assertThat((String) JsonPath.read(created.body(), "$.ingredients[0].genericName")).startsWith("Generic A");
        assertThat((String) JsonPath.read(created.body(), "$.baseUnitCode")).isEqualTo("TABLET");
        assertThat(actions(id(created))).containsExactly("CATALOG_ENTRY_CREATED");
    }

    @Test
    void everyBrokenRuleIsReportedTogether() throws Exception {
        Refs r = refs();
        var response = post("/products", product(code("P"), r, "", pack(null, "Strip", 10, false, true, true), null));

        assertError(response, 422, "PRODUCT_RULES_VIOLATED");
        assertThat(strings(response, "$.violations")).contains("COMPOSITION_REQUIRED", "NO_BASE_PACK");
    }

    @Test
    void newReferencesMustBeActive_existingOnesMayHaveBeenDeactivated() throws Exception {
        Refs r = refs();
        String code = code("P");
        var created = post("/products", product(code, r, ingredient(r.genericA(), "500", "MG"), basicPacks(), null));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);

        post("/manufacturers/" + r.manufacturerId() + "/deactivate", "");

        var another = post("/products", product(code("P"), r, ingredient(r.genericA(), "500", "MG"), basicPacks(), null));
        assertError(another, 422, "REFERENCE_NOT_FOUND");
        assertThat((String) JsonPath.read(another.body(), "$.field")).isEqualTo("manufacturerId");

        var kept = put("/products/" + id(created), product(code, r, ingredient(r.genericA(), "650", "MG"),
                existingPacks(created), version(created)));
        assertThat(kept.statusCode()).as(kept.body()).isEqualTo(200);                 // C16

        var unknownGeneric = post("/products", product(code("P"), refs(), ingredient(999_999_999L, null, null),
                basicPacks(), null));
        assertThat((String) JsonPath.read(unknownGeneric.body(), "$.field")).isEqualTo("ingredients[0].genericId");
    }

    @Test
    void codesAndBarcodesAreUniqueAcrossProducts() throws Exception {
        Refs r = refs();
        String code = code("P");
        String barcode = barcode();
        assertThat(post("/products", product(code, r, ingredient(r.genericA(), "500", "MG"),
                pack(null, "Tablet", 1, true, true, true, barcode), null)).statusCode()).isEqualTo(201);

        assertError(post("/products", product(code, r, ingredient(r.genericA(), "500", "MG"), basicPacks(), null)),
                409, "DUPLICATE_PRODUCT_CODE");
        var sameBarcode = post("/products", product(code("P"), r, ingredient(r.genericA(), "500", "MG"),
                pack(null, "Tablet", 1, true, true, true, barcode), null));
        assertError(sameBarcode, 409, "DUPLICATE_BARCODE");
        assertThat((String) JsonPath.read(sameBarcode.body(), "$.barcode")).isEqualTo(barcode);
    }

    @Test
    void updateCanSwapDefaultsChainRenamesMoveBarcodesAndReplaceComposition() throws Exception {
        Refs r = refs();
        String code = code("P");
        String barcode = barcode();
        var created = post("/products", product(code, r, ingredient(r.genericA(), "500", "MG"), String.join(",",
                pack(null, "Tablet", 1, true, true, false),
                pack(null, "Strip", 10, false, false, true, barcode),
                pack(null, "Box", 100, false, false, false)), null));
        long tablet = packId(created, "Tablet"), strip = packId(created, "Strip"), box = packId(created, "Box");

        // Every change here would trip a unique index if Hibernate wrote it in a naive order.
        var updated = put("/products/" + id(created), product(code, r, ingredient(r.genericB(), "250", "MG"), String.join(",",
                pack(tablet, "Tablet", 1, true, false, false),
                pack(strip, "Box", 10, false, true, true),              // Strip → "Box", takes the sale default
                pack(box, "Carton", 100, false, false, false, barcode)), // Box → "Carton", takes Strip's barcode
                version(created)));

        assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
        assertThat(numbers(updated, "$.packs[?(@.name == 'Box')].baseQty").get(0).intValue()).isEqualTo(10);
        assertThat(strings(updated, "$.packs[?(@.name == 'Carton')].barcodes[0]")).containsExactly(barcode);
        assertThat(strings(updated, "$.packs[?(@.defaultSale == true)].name")).containsExactly("Box");
        assertThat(numbers(updated, "$.ingredients[*].genericId")).extracting(Number::longValue).containsExactly(r.genericB());
        assertThat(version(updated)).isGreaterThan(version(created));

        String currentPacks = String.join(",",                                          // the packs as they are now
                pack(tablet, "Tablet", 1, true, false, false),
                pack(strip, "Box", 10, false, true, true),
                pack(box, "Carton", 100, false, false, false, barcode));
        assertThat(put("/products/" + id(created), product(code, r, ingredient(r.genericB(), "250", "MG"),
                currentPacks, version(created))).statusCode()).isEqualTo(409);           // stale
        assertThat(actions(id(created))).containsExactly("CATALOG_ENTRY_CREATED", "CATALOG_ENTRY_UPDATED");
    }

    @Test
    void packsAreNeverDroppedOrRescaled_codeAndBaseUnitAreFixed() throws Exception {
        Refs r = refs();
        String code = code("P");
        var created = post("/products", product(code, r, ingredient(r.genericA(), "500", "MG"), basicPacks(), null));
        long tablet = packId(created, "Tablet"), strip = packId(created, "Strip");
        String tabletOnly = pack(tablet, "Tablet", 1, true, true, false);

        assertThat(violations(put("/products/" + id(created), product(code, r, ingredient(r.genericA(), "500", "MG"),
                pack(tablet, "Tablet", 1, true, true, true), version(created))))).contains("PACK_MISSING");
        assertThat(violations(put("/products/" + id(created), product(code, r, ingredient(r.genericA(), "500", "MG"),
                tabletOnly + "," + pack(strip, "Strip", 20, false, false, true), version(created)))))
                .contains("PACK_QTY_IMMUTABLE");
        assertThat(violations(put("/products/" + id(created), product(code("P"), r, ingredient(r.genericA(), "500", "MG"),
                existingPacks(created), version(created))))).contains("CODE_IMMUTABLE");
        assertThat(violations(put("/products/" + id(created), product(code, r.withUnit(unitId("ML")),
                ingredient(r.genericA(), "500", "MG"), existingPacks(created), version(created)))))
                .contains("BASE_UNIT_IMMUTABLE");
    }

    @Test
    void searchByTextKindGenericAndCategoryIncludingSubcategories() throws Exception {
        Refs r = refs();
        long child = id(post("/categories", """
                {"parentId": %d, "code": "%s", "name": "Child %s"}""".formatted(r.categoryId(), code("CT"), UUID.randomUUID())));
        String code = code("P");
        long id = id(post("/products", product(code, r.withCategory(child), ingredient(r.genericA(), "500", "MG"),
                basicPacks(), null)));

        assertThat(total("/products?q=" + code)).isEqualTo(1);
        assertThat(total("/products?q=" + code + "&categoryId=" + r.categoryId())).isEqualTo(1);    // parent finds child's
        assertThat(total("/products?genericId=" + r.genericA())).isEqualTo(1);
        assertThat(total("/products?genericId=" + r.genericB())).isZero();
        assertThat(total("/products?q=" + code + "&kind=MEDICINE")).isEqualTo(1);
        assertThat(total("/products?q=" + code + "&kind=COSMETIC")).isZero();
        assertThat(get("/products?kind=NOPE").statusCode()).isEqualTo(400);

        post("/products/" + id + "/deactivate", "");
        assertThat(total("/products?q=" + code + "&active=true")).isZero();
    }

    @Test
    void cashiersReadProducts_onlyManagersChangeThem() throws Exception {
        String cashier = createSession(user(Map.of(CatalogAccessRules.READ, Set.of(AccessScope.company(1L)))), Map.of());
        assertThat(send(withSession(request(API + "/products"), cashier).GET()).statusCode()).isEqualTo(200);
        assertThat(send(withSession(json(request(API + "/products")), cashier)
                .POST(BodyPublishers.ofString("{}"))).statusCode()).isEqualTo(403);
    }

    @Test
    void aScannedBarcodeFindsItsExactPack_normalisedLikeStorage() throws Exception {
        Refs r = refs();
        String code = code("P");
        String barcode = "AB" + barcode();
        post("/products", product(code, r, ingredient(r.genericA(), "500", "MG"), String.join(",",
                pack(null, "Tablet", 1, true, true, false),
                pack(null, "Box", 100, false, false, true, barcode)), null));

        var match = get("/barcodes/" + barcode.toLowerCase(Locale.ROOT).substring(0, 5) + "%20" + barcode.substring(5).toLowerCase(Locale.ROOT));

        assertThat(match.statusCode()).as(match.body()).isEqualTo(200);
        assertThat((String) JsonPath.read(match.body(), "$.barcode")).isEqualTo(barcode);
        assertThat((String) JsonPath.read(match.body(), "$.productCode")).isEqualTo(code);
        assertThat((String) JsonPath.read(match.body(), "$.packName")).isEqualTo("Box");
        assertThat(((Number) JsonPath.read(match.body(), "$.packBaseQty")).intValue()).isEqualTo(100);
        assertThat((String) JsonPath.read(match.body(), "$.baseUnitCode")).isEqualTo("TABLET");
        assertThat((Boolean) JsonPath.read(match.body(), "$.saleable")).isTrue();
    }

    @Test
    void unknownOrGarbageBarcodesAreNotFound_inactiveOnesAreFoundButNotSaleable() throws Exception {
        assertError(get("/barcodes/" + barcode()), 404, "BARCODE_NOT_FOUND");
        assertError(get("/barcodes/a%21b"), 404, "BARCODE_NOT_FOUND");          // "a!b": invalid, no query
        assertError(get("/barcodes/" + "9".repeat(80)), 404, "BARCODE_NOT_FOUND");

        Refs r = refs();
        String barcode = barcode();
        long id = id(post("/products", product(code("P"), r, ingredient(r.genericA(), "500", "MG"),
                pack(null, "Tablet", 1, true, true, true, barcode), null)));
        post("/products/" + id + "/deactivate", "");

        var match = get("/barcodes/" + barcode);
        assertThat(match.statusCode()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(match.body(), "$.productActive")).isFalse();
        assertThat((Boolean) JsonPath.read(match.body(), "$.saleable")).isFalse();
    }

    @Test
    void cashiersCanScan_usersWithoutCatalogReadCannot() throws Exception {
        String cashier = createSession(user(Map.of(CatalogAccessRules.READ, Set.of(AccessScope.company(1L)))), Map.of());
        assertThat(send(withSession(request(API + "/barcodes/" + barcode()), cashier).GET()).statusCode()).isEqualTo(404);

        String nobody = createSession(user(Map.of()), Map.of());
        assertThat(send(withSession(request(API + "/barcodes/" + barcode()), nobody).GET()).statusCode()).isEqualTo(403);
        assertThat(send(request(API + "/barcodes/" + barcode()).GET()).statusCode()).isEqualTo(401);
    }

    @Test
    void customFieldDefinitions_everyTypeIsAccepted_optionsOnlyGrow() throws Exception {
        for (String type : List.of("TEXT", "NUMBER", "BOOLEAN", "DATE")) customField(fieldCode(), type, "null", false);
        String code = fieldCode();
        long id = customField(code, "SELECT", "[\"Room temperature\", \"Cold chain\"]", false);

        assertError(post("/custom-fields", """
                {"code": "%s", "name": "Field %s", "type": "TEXT", "options": ["x"], "required": false, "sortOrder": 0}"""
                .formatted(fieldCode(), fieldCode())), 422, "CUSTOM_FIELD_DEFINITION_INVALID");
        assertError(post("/custom-fields", """
                {"code": "%s", "name": "FIELD %s", "type": "TEXT", "options": null, "required": false, "sortOrder": 0}"""
                .formatted(fieldCode(), code)), 409, "DUPLICATE_NAME");

        var removed = put("/custom-fields/" + id, """
                {"name": "Field %s", "options": ["Cold chain"], "required": false, "sortOrder": 1, "version": 0}"""
                .formatted(code));
        assertError(removed, 422, "CUSTOM_FIELD_DEFINITION_INVALID");
        assertThat((String) JsonPath.read(removed.body(), "$.reason")).isEqualTo("OPTION_REMOVED");

        var grown = put("/custom-fields/" + id, """
                {"name": "Field %s", "options": ["Cold chain", "Room temperature", "Frozen"], "required": false,
                 "sortOrder": 1, "version": 0}""".formatted(code));
        assertThat(grown.statusCode()).as(grown.body()).isEqualTo(200);
        assertThat(strings(grown, "$.options")).containsExactly("Cold chain", "Room temperature", "Frozen");
    }

    @Test
    void productsCarryValidatedCanonicalCustomValues() throws Exception {
        Refs r = refs();
        String storage = fieldCode(), discount = fieldCode();
        customField(storage, "SELECT", "[\"Room temperature\", \"Cold chain\"]", false);
        customField(discount, "NUMBER", "null", false);

        var created = post("/products", product(code("P"), r, ingredient(r.genericA(), "500", "MG"), basicPacks(), null,
                "{\"%s\": \"cold chain\", \"%s\": \"12.50\"}".formatted(storage.toLowerCase(Locale.ROOT), discount)));
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        assertThat((String) JsonPath.read(created.body(), "$.customFields." + storage)).isEqualTo("Cold chain");
        assertThat((String) JsonPath.read(created.body(), "$.customFields." + discount)).isEqualTo("12.5");

        var bad = post("/products", product(code("P"), r, ingredient(r.genericA(), "500", "MG"), basicPacks(), null,
                "{\"%s\": \"Frozen\", \"%s\": \"lots\", \"NO_SUCH_FIELD\": \"1\"}".formatted(storage, discount)));
        assertThat(violations(bad)).contains("CUSTOM_FIELD_INVALID");
        assertThat((String) JsonPath.read(bad.body(), "$.customFields." + storage)).isEqualTo("NOT_AN_OPTION");
        assertThat((String) JsonPath.read(bad.body(), "$.customFields." + discount)).isEqualTo("NOT_A_NUMBER");
        assertThat((String) JsonPath.read(bad.body(), "$.customFields.NO_SUCH_FIELD")).isEqualTo("UNKNOWN_FIELD");
    }

    @Test
    void requiredAppliesWhileActive_valuesOfInactiveFieldsAreKept() throws Exception {
        Refs r = refs();
        String note = fieldCode();
        long fieldId = customField(note, "TEXT", "null", true);
        try {
            var missing = post("/products", product(code("P"), r, ingredient(r.genericA(), "500", "MG"), basicPacks(), null));
            assertThat((String) JsonPath.read(missing.body(), "$.customFields." + note)).isEqualTo("REQUIRED");

            String code = code("P");
            var created = post("/products", product(code, r, ingredient(r.genericA(), "500", "MG"), basicPacks(), null,
                    "{\"%s\": \"Keep dry\"}".formatted(note)));
            assertThat(created.statusCode()).as(created.body()).isEqualTo(201);

            post("/custom-fields/" + fieldId + "/deactivate", "");
            var updated = put("/products/" + id(created), product(code, r, ingredient(r.genericA(), "500", "MG"),
                    existingPacks(created), version(created)));                      // no customFields sent
            assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
            assertThat((String) JsonPath.read(updated.body(), "$.customFields." + note)).isEqualTo("Keep dry");
        } finally {
            post("/custom-fields/" + fieldId + "/deactivate", "");   // a required field would break every other product test
        }
    }

    // ---- fixtures ----

    private Refs refs() throws Exception {
        String m = code("MF"), a = code("GN"), b = code("GN");
        return new Refs(unitId("TABLET"),
                id(post("/categories", """
                        {"parentId": null, "code": "%s", "name": "Cat %s"}""".formatted(code("CT"), UUID.randomUUID()))),
                id(post("/manufacturers", """
                        {"code": "%s", "name": "Maker %s"}""".formatted(m, m))),
                id(post("/generics", """
                        {"code": "%s", "name": "Generic A %s"}""".formatted(a, a))),
                id(post("/generics", """
                        {"code": "%s", "name": "Generic B %s"}""".formatted(b, b))));
    }

    private static String product(String code, Refs r, String ingredients, String packs, Long version) {
        return product(code, r, ingredients, packs, version, "{}");
    }

    private static String product(String code, Refs r, String ingredients, String packs, Long version, String customFields) {
        return """
                {"code": "%s", "name": "Cetamol %s", "kind": "MEDICINE", "categoryId": %d, "manufacturerId": %d,
                 "dosageForm": "TABLET", "strengthText": "500 mg", "baseUnitId": %d, "vatCategory": "EXEMPT",
                 "prescriptionRequired": false, "controlledClass": "NONE", "expiryTracked": true,
                 "ingredients": [%s], "packs": [%s], "customFields": %s, "version": %s}""".formatted(
                code, code, r.categoryId(), r.manufacturerId(), r.unitId(), ingredients, packs, customFields, version);
    }

    private long customField(String code, String type, String options, boolean required) throws Exception {
        var response = post("/custom-fields", """
                {"code": "%s", "name": "Field %s", "type": "%s", "options": %s, "required": %b, "sortOrder": 1}"""
                .formatted(code, code, type, options, required));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return id(response);
    }

    private static String fieldCode() {
        return "F_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private static String ingredient(long genericId, String value, String unit) {
        return """
                {"genericId": %d, "strengthValue": %s, "strengthUnit": %s}""".formatted(
                genericId, value, unit == null ? "null" : "\"" + unit + "\"");
    }

    private static String pack(Long id, String name, int qty, boolean base, boolean defaultSale, boolean defaultPurchase,
                               String... barcodes) {
        String codes = Arrays.stream(barcodes).map(b -> "\"" + b + "\"").collect(Collectors.joining(","));
        return """
                {"id": %s, "name": "%s", "baseQty": %d, "base": %b, "sellable": true, "purchasable": true,
                 "defaultSale": %b, "defaultPurchase": %b, "active": true, "barcodes": [%s]}""".formatted(
                id, name, qty, base, defaultSale, defaultPurchase, codes);
    }

    private static String basicPacks() {
        return pack(null, "Tablet", 1, true, true, false) + "," + pack(null, "Strip", 10, false, false, true);
    }

    /** The two packs from basicPacks(), sent back unchanged with their ids. */
    private static String existingPacks(HttpResponse<String> product) {
        return pack(packId(product, "Tablet"), "Tablet", 1, true, true, false) + ","
                + pack(packId(product, "Strip"), "Strip", 10, false, false, true);
    }

    // ---- helpers ----

    private long unitId(String code) throws Exception {
        return numbers(get("/units"), "$[?(@.code == '" + code + "')].id").get(0).longValue();
    }

    private int total(String path) throws Exception {
        var response = get(path);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JsonPath.read(response.body(), "$.total");
    }

    private static List<String> violations(HttpResponse<String> response) {
        assertError(response, 422, "PRODUCT_RULES_VIOLATED");
        return strings(response, "$.violations");
    }

    private static long packId(HttpResponse<String> product, String name) {
        return numbers(product, "$.packs[?(@.name == '" + name + "')].id").get(0).longValue();
    }

    private static List<String> strings(HttpResponse<String> response, String path) {
        return JsonPath.read(response.body(), path);
    }

    private static List<Number> numbers(HttpResponse<String> response, String path) {
        return JsonPath.read(response.body(), path);
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo(code);
    }

    private List<String> actions(long productId) {
        return jdbc.queryForList("SELECT action FROM dbo.audit_log WHERE entity_type = 'Product' AND entity_id = ? ORDER BY id",
                String.class, String.valueOf(productId));
    }

    private static String code(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private static String barcode() {
        return "89" + ThreadLocalRandom.current().nextLong(10_000_000_000L, 100_000_000_000L);
    }

    private static long id(HttpResponse<String> response) {
        return ((Number) JsonPath.read(response.body(), "$.id")).longValue();
    }

    private static long version(HttpResponse<String> response) {
        return ((Number) JsonPath.read(response.body(), "$.version")).longValue();
    }

    private PharmaUserPrincipal user(Map<String, Set<AccessScope>> permissions) {
        return new PharmaUserPrincipal(0L, unique("catalog.user"), "User", null, true, false, false, permissions);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return send(asAdmin(request(API + path)).GET());
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        var builder = asAdmin(json(request(API + path)));
        return send(body.isEmpty() ? builder.POST(BodyPublishers.noBody()) : builder.POST(BodyPublishers.ofString(body)));
    }

    private HttpResponse<String> put(String path, String body) throws Exception {
        return send(asAdmin(json(request(API + path))).PUT(BodyPublishers.ofString(body)));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private static HttpRequest.Builder json(HttpRequest.Builder request) {
        return request.header("Content-Type", "application/json");
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}