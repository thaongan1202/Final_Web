package com.utecommerce.config;

import org.hibernate.dialect.DatabaseVersion;
import org.hibernate.dialect.MySQLDialect;
import org.hibernate.dialect.RowLockStrategy;
import org.hibernate.dialect.lock.internal.MySQLLockingSupport;
import org.hibernate.dialect.lock.spi.ConnectionLockTimeoutStrategy;
import org.hibernate.dialect.lock.spi.LockingSupport;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;

/**
 * Custom MySQLDialect tương thích 100% với cả MySQL 8.x local lẫn TiDB Cloud Serverless.
 *
 * <p>Hibernate 7's mặc định {@link MySQLDialect} sinh cú pháp {@code SELECT ... FOR UPDATE OF <alias>}
 * (hỗ trợ trên MySQL 8.0+) và đặt {@code innodb_lock_wait_timeout = 100000}.
 * TiDB Cloud không hỗ trợ mệnh đề {@code OF <alias>} (lỗi SQL 1064) và giới hạn timeout tối đa 3600s,
 * gây lỗi 500 ở các thao tác khóa bi quan (Thêm giỏ hàng, Đặt hàng, Hủy đơn, Hoàn tiền ví).
 * Dialect này dùng chuẩn {@code SELECT ... FOR UPDATE} chạy mượt trên cả MySQL lẫn TiDB Cloud.
 */
public class TiDBCompatibleMySQLDialect extends MySQLDialect {

    private static final LockingSupport TIDB_SAFE_LOCKING_SUPPORT = new TiDBSafeLockingSupport();

    public TiDBCompatibleMySQLDialect() {
        super();
    }

    public TiDBCompatibleMySQLDialect(DatabaseVersion version) {
        super(version);
    }

    public TiDBCompatibleMySQLDialect(DialectResolutionInfo info) {
        super(info);
    }

    @Override
    protected boolean supportsAliasLocks() {
        return false;
    }

    @Override
    public LockingSupport getLockingSupport() {
        return TIDB_SAFE_LOCKING_SUPPORT;
    }

    private static final class TiDBSafeLockingSupport extends MySQLLockingSupport {

        private static final ConnectionLockTimeoutStrategy TIDB_TIMEOUT_STRATEGY =
                new ConnectionLockTimeoutStrategyImpl(3600);

        @Override
        public RowLockStrategy getWriteRowLockStrategy() {
            return RowLockStrategy.NONE;
        }

        @Override
        public ConnectionLockTimeoutStrategy getConnectionLockTimeoutStrategy() {
            return TIDB_TIMEOUT_STRATEGY;
        }
    }
}
