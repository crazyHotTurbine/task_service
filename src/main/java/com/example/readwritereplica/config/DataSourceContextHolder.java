package com.example.readwritereplica.config;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.function.Supplier;

@Slf4j
public class DataSourceContextHolder {

    private static final ThreadLocal<DataSourceType> contextHolder = new ThreadLocal<>();
    private static final ThreadLocal<String> contextDescription = new ThreadLocal<>();

    @Getter
    public enum DataSourceType {
        MASTER("Master Database"),
        REPLICA("Replica Database");

        private final String description;

        DataSourceType(String description) {
            this.description = description;
        }
    }

    public static void setDataSourceType(DataSourceType dataSourceType) {
        setDataSourceType(dataSourceType, null);
    }

    public static void setDataSourceType(DataSourceType dataSourceType, String description) {
        contextHolder.set(dataSourceType);
        contextDescription.set(description);
        log.debug("Switched to {} datasource: {}", dataSourceType, description);
    }

    public static void setMaster() {
        setMaster(null);
    }

    public static void setMaster(String description) {
        setDataSourceType(DataSourceType.MASTER, description);
    }

    public static void setReplica() {
        setReplica(null);
    }

    public static void setReplica(String description) {
        setDataSourceType(DataSourceType.REPLICA, description);
    }

    public static DataSourceType getDataSourceType() {
        DataSourceType dataSourceType = contextHolder.get();
        // Если контекст не установлен, по умолчанию используем MASTER для безопасности
        if (dataSourceType == null) {
            log.warn("DataSource context is not set, defaulting to MASTER");
            return DataSourceType.MASTER;
        }
        return dataSourceType;
    }

    public static String getContextDescription() {
        return contextDescription.get();
    }

    public static void clear() {
        DataSourceType previous = contextHolder.get();
        String description = contextDescription.get();

        contextHolder.remove();
        contextDescription.remove();

        log.debug("Cleared datasource context: {} - {}", previous, description);
    }

    public static boolean isMaster() {
        return DataSourceType.MASTER.equals(getDataSourceType());
    }

    public static boolean isReplica() {
        return DataSourceType.REPLICA.equals(getDataSourceType());
    }

    /**
     * Безопасное выполнение кода с указанным DataSource
     */
    public static <T> T executeWithDataSource(DataSourceType dataSourceType,
                                              Supplier<T> supplier) {
        DataSourceType previous = getDataSourceType();

        try {
            setDataSourceType(dataSourceType, "Temporary execution");
            return supplier.get();
        } finally {
            if (previous != null) {
                setDataSourceType(previous, "Restoring previous");
            } else {
                clear();
            }
        }
    }

    /**
     * Выполнение в контексте MASTER
     */
    public static <T> T executeWithMaster(Supplier<T> supplier) {
        return executeWithDataSource(DataSourceType.MASTER, supplier);
    }

    /**
     * Выполнение в контексте REPLICA
     */
    public static <T> T executeWithReplica(Supplier<T> supplier) {
        return executeWithDataSource(DataSourceType.REPLICA, supplier);
    }
}