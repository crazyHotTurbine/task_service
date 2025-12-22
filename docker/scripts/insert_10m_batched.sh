#!/bin/bash
set -e

echo "=== Batched Insertion of 10 million records with GAP=1,000,000 ==="

DB_USER="replication_user"
DB_NAME="tasks"
GAP=1000000  # Шаг между позициями = 1 миллион

# Проверяем существование таблицы
echo "Checking if tasks table exists..."
if ! docker exec pg-master psql -U $DB_USER -d $DB_NAME -c "\dt tasks" 2>/dev/null | grep -q "tasks"; then
    echo "ERROR: Table 'tasks' does not exist."
    exit 1
fi

# Очистка данных
read -p "Do you want to clear existing data first? (y/N): " -n 1 -r
echo
if [[ $REPLY =~ ^[Yy]$ ]]; then
    echo "Clearing existing data and resetting sequence..."
    docker exec pg-master psql -U $DB_USER -d $DB_NAME -c "TRUNCATE tasks RESTART IDENTITY;"
fi

# Параметры вставки
TOTAL_RECORDS=10000000
BATCH_SIZE=100000  # УМЕНЬШИЛИ с 1M до 100K для безопасности
BATCHES=$((TOTAL_RECORDS / BATCH_SIZE))

echo "Inserting $TOTAL_RECORDS records in $BATCHES batches of $BATCH_SIZE..."
echo "GAP between positions: $GAP"
echo "Position will be: id * $GAP"

START_TIME=$(date +%s)

for ((i=1; i<=BATCHES; i++)); do
    BATCH_START=$(( (i-1) * BATCH_SIZE + 1 ))
    BATCH_END=$(( i * BATCH_SIZE ))
    
    echo "Batch $i/$BATCHES: records $BATCH_START to $BATCH_END"
    
    # Вставляем с использованием GAP и явным приведением к BIGINT
    echo "Executing INSERT..."
    docker exec pg-master psql -U $DB_USER -d $DB_NAME -c "
    INSERT INTO tasks (name, position, version, deleted)
    SELECT 
        'Task_' || g::text, 
        g::bigint * $GAP,      -- ЯВНОЕ приведение к BIGINT
        1,                      
        FALSE                   
    FROM generate_series($BATCH_START, $BATCH_END) g;"
    
    # Проверяем результат
    if [ $? -ne 0 ]; then
        echo "ERROR: INSERT failed for batch $i"
        exit 1
    fi
    
    # Прогресс
    PROGRESS=$((i * 100 / BATCHES))
    CURRENT_COUNT=$(docker exec pg-master psql -U $DB_USER -d $DB_NAME -t -c "SELECT COUNT(*) FROM tasks;" | tr -d ' ')
    echo "Progress: $PROGRESS% ($CURRENT_COUNT records inserted)"
    
    # Пауза между батчами
    if [[ $i -lt $BATCHES ]]; then
        echo "Pausing for 1 second..."
        sleep 1
    fi
done

END_TIME=$(date +%s)
DURATION=$((END_TIME - START_TIME))

# Результаты
FINAL_COUNT=$(docker exec pg-master psql -U $DB_USER -d $DB_NAME -t -c "SELECT COUNT(*) FROM tasks;" | tr -d ' ')
if [[ $DURATION -gt 0 ]]; then
    RATE=$((TOTAL_RECORDS / DURATION))
else
    RATE=0
fi

echo ""
echo "=== BATCH INSERTION COMPLETE ==="
echo "Total time: ${DURATION} seconds"
echo "Records inserted: $FINAL_COUNT"
echo "Average rate: $RATE records/second"

# Проверяем распределение по партициям
echo ""
echo "=== DATA DISTRIBUTION ACROSS HASH PARTITIONS ==="
docker exec pg-master psql -U $DB_USER -d $DB_NAME -c "
SELECT 
    tableoid::regclass as partition_name,
    COUNT(*) as record_count,
    ROUND(COUNT(*) * 100.0 / SUM(COUNT(*)) OVER(), 2) as percentage
FROM tasks 
GROUP BY tableoid
ORDER BY partition_name;"

# Проверяем корректность позиций
echo ""
echo "=== POSITION RANGE CHECK ==="
docker exec pg-master psql -U $DB_USER -d $DB_NAME -c "
SELECT 
    MIN(position) as min_position,
    MAX(position) as max_position,
    AVG(position) as avg_position,
    COUNT(DISTINCT position) as unique_positions,
    pg_size_pretty(MAX(position)::bigint - MIN(position)::bigint) as total_range
FROM tasks;"

echo "✅ Batched insertion completed successfully!"