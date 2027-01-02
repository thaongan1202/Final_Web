package com.utecommerce.m3;

import com.utecommerce.entity.Store;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * M3-01/02/03: TiDB trên Render báo lỗi với "FOR UPDATE OF alias" làm /cart/add trả 500.
 * Test chạy bằng đúng dialect của môi trường thật và soi câu SQL khóa dòng được sinh ra.
 */
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:m3tidb;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.jpa.database-platform=com.utecommerce.config.TiDBCompatibleMySQLDialect",
        "spring.jpa.properties.hibernate.dialect=com.utecommerce.config.TiDBCompatibleMySQLDialect",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector="
                + "com.utecommerce.m3.TiDBLockingSqlTest$SqlRecorder"})
class TiDBLockingSqlTest extends M3TestSupport {

    private static final List<String> LOCKING_SQL = new CopyOnWriteArrayList<>();

    public static class SqlRecorder implements StatementInspector {
        @Override
        public String inspect(String sql) {
            String normalized = sql.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (normalized.contains("for update")) {
                LOCKING_SQL.add(normalized);
            }
            return sql;
        }
    }

    @Autowired TransactionTemplate transactionTemplate;
    @Autowired EntityManager entityManager;

    @Test
    @DisplayName("Khóa giỏ hàng, đơn, thanh toán và ví đều dùng FOR UPDATE thuần, không có OF alias")
    void lockingSqlIsSupportedByTiDB() {
        LOCKING_SQL.clear();
        cartService.addToCart(customer.getId(), variantA.getId(), 1);
        assertLocked("from carts");

        transactionTemplate.executeWithoutResult(tx -> {
            orderRepository.findByIdForUpdate(1L);
            orderRepository.findByGroupCodeForUpdate("GRP");
        });
        assertLocked("from orders");

        transactionTemplate.executeWithoutResult(tx -> paymentRepository.findByTransactionRefForUpdate("REF"));
        assertLocked("from payments");

        // Cùng lệnh với WalletServiceImpl.lockFresh
        transactionTemplate.executeWithoutResult(tx ->
                entityManager.refresh(entityManager.find(Store.class, storeA.getId()), LockModeType.PESSIMISTIC_WRITE));
        assertLocked("from stores");
    }

    private void assertLocked(String table) {
        assertThat(LOCKING_SQL).as("SQL khóa " + table).isNotEmpty()
                .allSatisfy(sql -> assertThat(sql).contains(table).endsWith("for update"));
        LOCKING_SQL.clear();
    }
}
