package com.openscm.devseed;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Seeds demo purchase orders, a confirmed supplier shipment, goods receipts and invoices when the app runs with the {@code dev} and
 * {@code demo} profiles (e.g. {@code mvn spring-boot:run -Dspring-boot.run.profiles=dev,demo}). Suppliers,
 * items and plants already come from the Flyway migrations. Everything goes through the REST API with the
 * {@code X-Demo-User} header so audit entries, domain events and X12 850 generation happen as usual.
 *
 * <p>Idempotent: if any purchase order whose remarks start with {@value #MARKER} exists, nothing is created.
 * Not a Flyway migration and never active in tests unless the {@code demo} profile is set explicitly.
 */
@Component
@Profile("dev & demo")
public class DemoDataSeeder implements ApplicationRunner {

    static final String MARKER = "[demo]";

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final Duration ASYNC_WAIT = Duration.ofSeconds(20);

    private final Environment environment;
    private RestClient client;

    public DemoDataSeeder(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            // local.server.port only exists once the web server is up, i.e. by the time runners execute
            client = RestClient.builder()
                    .baseUrl("http://localhost:" + environment.getRequiredProperty("local.server.port"))
                    .build();
            if (alreadySeeded()) {
                log.info("Demo data already present, skipping seed");
                return;
            }
            seed();
            log.info("Demo data seeded");
        } catch (RuntimeException e) {
            log.warn("Demo data seeding failed; the app keeps running", e);
        }
    }

    private boolean alreadySeeded() {
        JsonNode page = get("/api/purchasing/orders?size=100");
        for (JsonNode po : page.get("content")) {
            JsonNode remarks = po.get("remarks");
            if (remarks != null && remarks.asText("").startsWith(MARKER)) {
                return true;
            }
        }
        return false;
    }

    private void seed() {
        // 1. DRAFT
        createPo("SUP001", "PLT001", "Draft order, not yet submitted", "buyer1",
                line("ITM001", 500, "12.50"));

        // 2. SUBMITTED (waiting for the approver)
        String submitted = createPo("SUP002", "PLT001", "Submitted, waiting for approval", "buyer1",
                line("ITM002", 200, "480.00"));
        submit(submitted, "buyer1");

        // 3. APPROVED (850 generated, nothing received yet)
        String approved = createApproved("SUP001", "PLT002", "Approved, awaiting delivery", "buyer1",
                line("ITM001", 1000, "12.50"), line("ITM004", 50, "2300.00"));
        // ... with a CONFIRMED supplier shipment (portal): a master pallet holding two mixed cartons
        String shipmentNo = shipWithMasterPallet(approved);

        // 4. PARTIALLY_RECEIVED, with an ON_HOLD invoice (price 10% above the PO)
        String partial = createApproved("SUP002", "PLT001", "Partially received, invoice on hold", "buyer2",
                line("ITM002", 400, "480.00"), line("ITM003", 1000, "95.00"));
        receive(partial, "buyer1", Map.of(1, 150));
        awaitStatus(partial, "PARTIALLY_RECEIVED");
        createInvoice("INV-DEMO-001", "SUP002", partial, "buyer2", Map.of(1, 150), Map.of(1, "528.00"), "JPY");

        // 5. RECEIVED, with a MATCHED invoice
        String received = createApproved("SUP003", "PLT002", "Fully received and invoiced", "buyer2",
                line("ITM003", 600, "95.00"));
        receive(received, "buyer1", Map.of(1, 600));
        awaitStatus(received, "RECEIVED");
        createInvoice("INV-DEMO-002", "SUP003", received, "buyer2", Map.of(1, 600), Map.of(1, "95.00"), "JPY");

        log.info("Seeded POs: {} (submitted), {} (approved, shipment {}), {} (partial), {} (received)",
                submitted, approved, shipmentNo, partial, received);
    }

    // ---- scenario helpers ----

    private record Line(String itemCode, int quantity, String unitPrice) {
    }

    private static Line line(String itemCode, int quantity, String unitPrice) {
        return new Line(itemCode, quantity, unitPrice);
    }

    private String createPo(String supplier, String plant, String remarks, String user, Line... lines) {
        List<Map<String, Object>> body = java.util.Arrays.stream(lines)
                .map(l -> Map.<String, Object>of(
                        "itemCode", l.itemCode(),
                        "quantity", l.quantity(),
                        "unitPrice", new java.math.BigDecimal(l.unitPrice()),
                        "deliveryDate", LocalDate.now().plusDays(14).toString()))
                .toList();
        JsonNode created = post("/api/purchasing/orders", user, Map.of(
                "supplierCode", supplier,
                "plantCode", plant,
                "orderDate", LocalDate.now().toString(),
                "requestedDeliveryDate", LocalDate.now().plusDays(14).toString(),
                "remarks", MARKER + " " + remarks,
                "currency", "JPY",
                "lines", body));
        return created.get("poNo").asText();
    }

    private void submit(String poNo, String user) {
        int version = get("/api/purchasing/orders/" + poNo).get("version").asInt();
        post("/api/purchasing/orders/" + poNo + "/submit", user, Map.of("version", version));
    }

    private String createApproved(String supplier, String plant, String remarks, String creator, Line... lines) {
        String poNo = createPo(supplier, plant, remarks, creator, lines);
        submit(poNo, creator);
        int version = get("/api/purchasing/orders/" + poNo).get("version").asInt();
        post("/api/purchasing/orders/" + poNo + "/approve", "approver1",
                Map.of("version", version, "comment", "Approved (demo)"));
        return poNo;
    }

    private void receive(String poNo, String user, Map<Integer, Integer> qtyByLine) {
        List<Map<String, Object>> lines = qtyByLine.entrySet().stream()
                .map(e -> Map.<String, Object>of("poLineNo", e.getKey(), "receivedQty", e.getValue()))
                .toList();
        post("/api/receiving/receipts", user, Map.of(
                "poNo", poNo,
                "receivedDate", LocalDate.now().toString(),
                "remarks", MARKER + " delivery",
                "lines", lines));
    }

    private void createInvoice(String invoiceNo, String supplier, String poNo, String user,
            Map<Integer, Integer> qty, Map<Integer, String> price, String currency) {
        List<Map<String, Object>> lines = qty.entrySet().stream()
                .map(e -> Map.<String, Object>of(
                        "poLineNo", e.getKey(),
                        "quantity", e.getValue(),
                        "unitPrice", new java.math.BigDecimal(price.get(e.getKey()))))
                .toList();
        post("/api/invoices", user, Map.of(
                "invoiceNo", invoiceNo,
                "supplierCode", supplier,
                "poNo", poNo,
                "invoiceDate", LocalDate.now().toString(),
                "currency", currency,
                "lines", lines));
    }

    /** supplier1 (SUP001) packs two MIXED cartons on one MASTER pallet and confirms the shipment. */
    private String shipWithMasterPallet(String poNo) {
        List<Map<String, Object>> carton = List.of(
                Map.of("poLineNo", 1, "qty", 100),
                Map.of("poLineNo", 2, "qty", 5));
        JsonNode shipment = post("/api/shipping/shipments", "supplier1", Map.of(
                "poNo", poNo,
                "shipDate", LocalDate.now().toString(),
                "eta", LocalDate.now().plusDays(2).toString(),
                "carrier", "Yamato Transport",
                "trackingNo", "DEMO-TRK-0001",
                "packages", List.of(
                        Map.of("type", "MASTER"),
                        Map.of("type", "MIXED", "parentIndex", 0, "lines", carton),
                        Map.of("type", "MIXED", "parentIndex", 0, "lines", carton))));
        post("/api/shipping/shipments/" + shipment.get("id").asLong() + "/confirm", "supplier1",
                Map.of("version", shipment.get("version").asInt()));
        return shipment.get("shipmentNo").asText();
    }

    /** The PO status after a goods receipt is updated by an async after-commit listener. */
    private void awaitStatus(String poNo, String expected) {
        await(() -> expected.equals(get("/api/purchasing/orders/" + poNo).get("status").asText()),
                "PO " + poNo + " to reach " + expected);
    }

    private static void await(BooleanSupplier condition, String what) {
        long deadline = System.nanoTime() + ASYNC_WAIT.toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted waiting for " + what, e);
            }
        }
        throw new IllegalStateException("Timed out waiting for " + what);
    }

    // ---- HTTP ----

    private JsonNode get(String path) {
        return client.get().uri(path).header("X-Demo-User", "buyer1").retrieve().body(JsonNode.class);
    }

    private JsonNode post(String path, String user, Object body) {
        return client.post().uri(path).header("X-Demo-User", user).body(body).retrieve().body(JsonNode.class);
    }
}
