package com.example.readwritereplica.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

import java.util.HashMap;
import java.util.Map;

@Slf4j
public class DataSourceRouting extends AbstractRoutingDataSource {

    private final Map<Object, Object> customTargetDataSources = new HashMap<>();

    @Override
    protected Object determineCurrentLookupKey() {
        return DataSourceContextHolder.getDataSourceType();
    }

    /**
     * Сохраняем копию targetDataSources для нашего использования
     */
    @Override
    public void setTargetDataSources(Map<Object, Object> targetDataSources) {
        super.setTargetDataSources(targetDataSources);
        this.customTargetDataSources.clear();
        this.customTargetDataSources.putAll(targetDataSources);
    }

    /**
     * Наш собственный метод для получения информации о DataSource
     */
    public Map<String, Object> getDataSourceInfo() {
        Map<String, Object> info = new HashMap<>();
        info.put("availableDataSources", customTargetDataSources.keySet());
        info.put("dataSourceCount", customTargetDataSources.size());
        return info;
    }

    /**
     * Проверяем существует ли DataSource
     */
    public boolean containsDataSource(DataSourceContextHolder.DataSourceType key) {
        return customTargetDataSources.containsKey(key);
    }
}