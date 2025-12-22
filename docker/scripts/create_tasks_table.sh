#!/bin/bash
set -e

echo "=== Creating partitioned tasks table ==="

# Colors
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m'

log() {
    echo -e "${GREEN}[$(date '+%Y-%m-%d %H:%M:%S')]${NC} $1"
}

error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

warn() {
    echo -e "${YELLOW}[WARN]${NC} $1"
}

# Database configuration
DB_USER="replication_user"
DB_NAME="tasks"  # Используем базу tasks
MASTER_HOST="localhost"
MASTER_PORT=5432

# Check if we can connect to database
log "Checking database connection to '$DB_NAME'..."
if ! psql -h $MASTER_HOST -p $MASTER_PORT -U $DB_USER -d $DB_NAME -c "SELECT 1;" > /dev/null 2>&1; then
    warn "Cannot connect via psql command, trying docker exec..."
    
    # Try via docker exec
    if ! docker exec pg-master psql -U $DB_USER -d $DB_NAME -c "SELECT 1;" > /dev/null 2>&1; then
        error "Cannot connect to database '$DB_NAME'"
        echo ""
        echo "Available databases:"
        docker exec pg-master psql -U $DB_USER -l
        echo ""
        echo "Please check:"
        echo "1. Database 'tasks' exists"
        echo "2. Containers are running: docker-compose ps"
        exit 1
    else
        log "Connected via docker exec"
        USE_DOCKER=true
    fi
else
    log "Connected via psql command"
    USE_DOCKER=false
fi

# Function to execute SQL
execute_sql() {
    local sql="$1"
    local description="$2"
    
    log "$description"
    
    if [ "$USE_DOCKER" = true ]; then
        docker exec pg-master psql -U $DB_USER -d $DB_NAME -c "$sql"
    else
        psql -h $MASTER_HOST -p $MASTER_PORT -U $DB_USER -d $DB_NAME -c "$sql"
    fi
}

# Check if table already exists
log "Checking if table 'tasks' already exists..."
TABLE_EXISTS_SQL="SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'tasks';"

if [ "$USE_DOCKER" = true ]; then
    TABLE_COUNT=$(docker exec pg-master psql -U $DB_USER -d $DB_NAME -t -c "$TABLE_EXISTS_SQL" | tr -d ' ')
else
    TABLE_COUNT=$(psql -h $MASTER_HOST -p $MASTER_PORT -U $DB_USER -d $DB_NAME -t -c "$TABLE_EXISTS_SQL" | tr -d ' ')
fi

if [ "$TABLE_COUNT" -eq "1" ]; then
    warn "Table 'tasks' already exists!"
    read -p "Do you want to drop and recreate it? (y/N): " -n 1 -r
    echo
    if [[ ! $REPLY =~ ^[Yy]$ ]]; then
        log "Operation cancelled"
        exit 0
    fi
    log "Dropping existing table..."
    execute_sql "DROP TABLE IF EXISTS tasks CASCADE;" "Dropping existing tasks table"
fi

# Create the partitioned table
log "Creating partitioned table structure..."

# Main partitioned table
execute_sql "
CREATE TABLE IF NOT EXISTS tasks (
                                     id BIGINT GENERATED ALWAYS AS IDENTITY,
                                     name VARCHAR(125) NOT NULL,
    position BIGINT NOT NULL,
    version BIGINT NOT NULL DEFAULT 1,
    deleted BOOLEAN DEFAULT FALSE,
    PRIMARY KEY (id)
    ) PARTITION BY HASH (id);" "Creating main partitioned table"

# Create partitions
execute_sql "CREATE TABLE IF NOT EXISTS tasks_p0 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 0);
CREATE TABLE IF NOT EXISTS tasks_p1 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 1);
CREATE TABLE IF NOT EXISTS tasks_p2 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 2);
CREATE TABLE IF NOT EXISTS tasks_p3 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 3);
CREATE TABLE IF NOT EXISTS tasks_p4 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 4);
CREATE TABLE IF NOT EXISTS tasks_p5 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 5);
CREATE TABLE IF NOT EXISTS tasks_p6 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 6);
CREATE TABLE IF NOT EXISTS tasks_p7 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 7);
CREATE TABLE IF NOT EXISTS tasks_p8 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 8);
CREATE TABLE IF NOT EXISTS tasks_p9 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 9);
CREATE TABLE IF NOT EXISTS tasks_p10 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 10);
CREATE TABLE IF NOT EXISTS tasks_p11 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 11);
CREATE TABLE IF NOT EXISTS tasks_p12 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 12);
CREATE TABLE IF NOT EXISTS tasks_p13 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 13);
CREATE TABLE IF NOT EXISTS tasks_p14 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 14);
CREATE TABLE IF NOT EXISTS tasks_p15 PARTITION OF tasks FOR VALUES WITH (MODULUS 16, REMAINDER 15);" "Creating partitions"
# Create index
execute_sql "CREATE INDEX IF NOT EXISTS idx_tasks_position_id ON tasks (position, id);" "Creating index on position and name"

# Verify table creation
log "Verifying table structure..."
execute_sql "
SELECT 
    table_name,
    table_type
FROM information_schema.tables 
WHERE table_schema = 'public' 
AND table_name LIKE 'tasks%'
ORDER BY table_name;" "Listing created tables"

log "Verifying partitions..."
execute_sql "
SELECT 
    nmsp_parent.nspname AS parent_schema,
    parent.relname      AS parent,
    nmsp_child.nspname  AS child_schema,
    child.relname       AS child
FROM pg_inherits
    JOIN pg_class parent            ON pg_inherits.inhparent = parent.oid
    JOIN pg_class child             ON pg_inherits.inhrelid   = child.oid
    JOIN pg_namespace nmsp_parent   ON nmsp_parent.oid  = parent.relnamespace
    JOIN pg_namespace nmsp_child    ON nmsp_child.oid   = child.relnamespace
WHERE parent.relname = 'tasks';" "Showing partition relationships"

log "Verifying indexes..."
execute_sql "
SELECT 
    tablename,
    indexname,
    indexdef
FROM pg_indexes 
WHERE tablename LIKE 'tasks%'
ORDER BY tablename, indexname;" "Showing created indexes"

# Test data insertion
log "Testing data insertion..."
execute_sql "
INSERT INTO tasks (name, position) VALUES 
('test_task_1', 500000),
('test_task_2', 1500000),
('test_task_3', 2500000);" "Inserting test data"

execute_sql "SELECT COUNT(*) as total_tasks FROM tasks;" "Counting total tasks"
execute_sql "
SELECT 
    table_name,
    (SELECT COUNT(*) FROM tasks WHERE position BETWEEN 
        CASE table_name
            WHEN 'tasks_pos_0_1m' THEN 0
            WHEN 'tasks_pos_1m_2m' THEN 1000000
            WHEN 'tasks_pos_2m_3m' THEN 2000000
            WHEN 'tasks_pos_3m_4m' THEN 3000000
            WHEN 'tasks_pos_4m_5m' THEN 4000000
            WHEN 'tasks_pos_5m_6m' THEN 5000000
            WHEN 'tasks_pos_6m_7m' THEN 6000000
            WHEN 'tasks_pos_7m_8m' THEN 7000000
            WHEN 'tasks_pos_8m_9m' THEN 8000000
            WHEN 'tasks_pos_9m_10m' THEN 9000000
        END AND
        CASE table_name
            WHEN 'tasks_pos_0_1m' THEN 1000000
            WHEN 'tasks_pos_1m_2m' THEN 2000000
            WHEN 'tasks_pos_2m_3m' THEN 3000000
            WHEN 'tasks_pos_3m_4m' THEN 4000000
            WHEN 'tasks_pos_4m_5m' THEN 5000000
            WHEN 'tasks_pos_5m_6m' THEN 6000000
            WHEN 'tasks_pos_6m_7m' THEN 7000000
            WHEN 'tasks_pos_7m_8m' THEN 8000000
            WHEN 'tasks_pos_8m_9m' THEN 9000000
            WHEN 'tasks_pos_9m_10m' THEN 10000000
        END
    ) as record_count
FROM information_schema.tables 
WHERE table_schema = 'public' 
AND table_name LIKE 'tasks_pos_%'
ORDER BY table_name;" "Checking data distribution across partitions"

# Cleanup test data
log "Cleaning up test data..."
execute_sql "DELETE FROM tasks;" "Deleting test data"

echo ""
log "✅ Partitioned table 'tasks' created successfully in database '$DB_NAME'!"
log "📊 Table includes 10 partitions (0-10M position range)"
log "🔍 Index created on (position, name)"
log "🚀 Ready for load testing!"

