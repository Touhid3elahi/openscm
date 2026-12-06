package com.openscm.devseed;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Uses its own in-memory database so the seeded rows never leak into other tests. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.profiles.active=dev,demo",
            "spring.datasource.url=jdbc:h2:mem:seedtest;MODE=Oracle;DB_CLOSE_DELAY=-1;DEFAULT_NULL_ORDERING=HIGH"
        })
class DemoDataSeederTests {

    @Autowired
    DemoDataSeeder seeder;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void seedsEveryStatusOnceAndIsIdempotent() throws Exception {
        List<String> statuses = List.of("DRAFT", "SUBMITTED", "APPROVED", "PARTIALLY_RECEIVED", "RECEIVED");
        await().atMost(Duration.ofSeconds(30)).until(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_order WHERE status = 'RECEIVED'", Integer.class) == 1);

        assertEquals(5, count("SELECT COUNT(*) FROM purchase_order"));
        for (String status : statuses) {
            assertEquals(1, count("SELECT COUNT(*) FROM purchase_order WHERE status = '" + status + "'"), status);
        }
        assertEquals(1, count("SELECT COUNT(*) FROM supplier_invoice WHERE status = 'MATCHED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM supplier_invoice WHERE status = 'ON_HOLD'"));
        await().atMost(Duration.ofSeconds(15)).until(() -> count("SELECT COUNT(*) FROM edi_message") == 3);
        assertEquals(1, count("SELECT COUNT(*) FROM shipment WHERE status = 'CONFIRMED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM shipment_package WHERE package_type = 'MASTER'"));
        assertEquals(2, count("SELECT COUNT(*) FROM shipment_package WHERE package_type = 'MIXED' "
                + "AND parent_package_id IS NOT NULL"));
        await().atMost(Duration.ofSeconds(15)).until(() ->
                count("SELECT COUNT(*) FROM expected_receipt WHERE source = 'PORTAL'") == 1);

        seeder.run(new DefaultApplicationArguments());

        assertEquals(5, count("SELECT COUNT(*) FROM purchase_order"));
        assertEquals(2, count("SELECT COUNT(*) FROM supplier_invoice"));
        assertEquals(1, count("SELECT COUNT(*) FROM shipment"));
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}
