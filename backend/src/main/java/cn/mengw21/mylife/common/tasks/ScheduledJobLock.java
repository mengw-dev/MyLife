package cn.mengw21.mylife.common.tasks;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.SQLException;

@Component
@RequiredArgsConstructor
public class ScheduledJobLock {

    private final JdbcTemplate jdbc;

    public void runIfAvailable(String name, Runnable task) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            // MySQL 在连接关闭时自动释放锁。执行期间保留同一连接。
            String lock = lockName(connection, name);
            if (!executeLockQuery(connection, "SELECT GET_LOCK(?, 0)", lock)) return null;
            try {
                task.run();
            } finally {
                executeLockQuery(connection, "SELECT RELEASE_LOCK(?)", lock);
            }
            return null;
        });
    }

    private String lockName(Connection connection, String job) throws SQLException {
        String database = connection.getCatalog();
        return "mylife:" + Integer.toUnsignedString(database.hashCode(), 16) + ":" + job;
    }

    private boolean executeLockQuery(Connection connection, String sql, String lock) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, lock);
            try (var result = statement.executeQuery()) {
                return result.next() && result.getInt(1) == 1;
            }
        }
    }
}
