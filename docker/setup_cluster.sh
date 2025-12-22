#!/bin/bash
set -e

echo "=== PostgreSQL Cluster Auto-Setup ==="
echo "Based on chat history with 15+ years PostgreSQL expert"
echo ""

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

log() {
    echo -e "${GREEN}[$(date '+%Y-%m-%d %H:%M:%S')]${NC} $1"
}

warn() {
    echo -e "${YELLOW}[WARNING]${NC} $1"
}

error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

# Check if Docker is running
if ! docker info > /dev/null 2>&1; then
    error "Docker is not running. Please start Docker first."
    exit 1
fi

log "Creating directory structure..."
mkdir -p pg_cluster/{config,scripts,pg_data}
cd pg_cluster

mkdir -p config/{master,sync_replica,async_replica}
mkdir -p pg_data/{master,sync_replica,async_replica}
sudo chmod 755 pg_data/{master,sync_replica,async_replica}

log "Creating configuration files..."

# Master postgresql.conf
cat > config/master/postgresql.conf << 'EOC'
# High Performance PostgreSQL 17 Configuration
# Optimized for 2000 RPS and 10M+ records

# Connection Settings
max_connections = 500
superuser_reserved_connections = 10

# Memory Settings
shared_buffers = 2GB
work_mem = 32MB
maintenance_work_mem = 512MB
effective_cache_size = 4GB

# WAL and Replication
wal_level = replica
max_wal_senders = 20
max_replication_slots = 20
synchronous_standby_names = '1(sync_replica)'

# Checkpoint and WAL
wal_buffers = 16MB
checkpoint_timeout = 15min
max_wal_size = 8GB
min_wal_size = 2GB
checkpoint_completion_target = 0.9

# Network
listen_addresses = '*'
port = 5432

# Performance
random_page_cost = 1.1
effective_io_concurrency = 200
maintenance_io_concurrency = 300

# Autovacuum
autovacuum_naptime = 10s
autovacuum_vacuum_scale_factor = 0.05
autovacuum_analyze_scale_factor = 0.02
autovacuum_vacuum_cost_delay = 10ms
autovacuum_vacuum_cost_limit = 1000

# Logging
log_destination = 'stderr'
logging_collector = on
log_directory = 'pg_log'
log_filename = 'postgresql-%Y-%m-%d_%H%M%S.log'
log_min_duration_statement = 1000
EOC

# Master pg_hba.conf
cat > config/master/pg_hba.conf << 'EOC'
# PostgreSQL Client Authentication Configuration File
local   all             all                                     trust
host    all             all             127.0.0.1/32            trust
host    all             all             ::1/128                 trust

# REPLICATION - CRITICAL
host    replication     replication_user    0.0.0.0/0            trust
host    replication     replication_user    ::/0                 trust

# Application connections
host    all             all                0.0.0.0/0            trust
host    all             all                ::/0                 trust
EOC

# Replica configs (simplified)
cp config/master/postgresql.conf config/sync_replica/
cp config/master/postgresql.conf config/async_replica/

log "Creating initialization scripts..."

# Master init script
cat > scripts/init-master.sh << 'EOC'
#!/bin/bash
set -e

echo "=== Starting master initialization ==="

# Copy configuration files
cp /docker-config/postgresql.conf /var/lib/postgresql/data/
cp /docker-config/pg_hba.conf /var/lib/postgresql/data/

# Set proper permissions
chown postgres:postgres /var/lib/postgresql/data/*.conf

# Restart PostgreSQL to apply configs
pg_ctl -D "$PGDATA" -m fast -w restart

# Wait for full startup
sleep 5

# Setup replication
psql -v ON_ERROR_STOP=0 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<-EOSQL
    -- Create user only if not exists
    DO \$\$
    BEGIN
        IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'replication_user') THEN
            CREATE USER replication_user WITH REPLICATION PASSWORD 'secure_password';
        END IF;
    END
    \$\$;

    -- Create replication slots if not exist
    SELECT pg_create_physical_replication_slot('sync_replica_slot') WHERE NOT EXISTS (
        SELECT 1 FROM pg_replication_slots WHERE slot_name = 'sync_replica_slot'
    );
    
    SELECT pg_create_physical_replication_slot('async_replica_slot') WHERE NOT EXISTS (
        SELECT 1 FROM pg_replication_slots WHERE slot_name = 'async_replica_slot'
    );
    
    -- Verify settings
    SHOW synchronous_standby_names;
    SELECT slot_name, active FROM pg_replication_slots;
EOSQL

echo "=== Master initialization completed successfully ==="
EOC

# Replica init script
cat > scripts/init-replica.sh << 'EOC'
#!/bin/bash
set -e

echo "=== Starting replica initialization for $(hostname) ==="

# Stop PostgreSQL if running
pg_ctl -D "$PGDATA" -m fast -w stop || true

# Clean directory
echo "Cleaning data directory..."
rm -rf "$PGDATA"/*

# Determine names
if [ "$(hostname)" = "pg-sync-replica" ]; then
    app_name="sync_replica"
    slot_name="sync_replica_slot"
    echo "I am SYNC replica"
else
    app_name="async_replica" 
    slot_name="async_replica_slot"
    echo "I am ASYNC replica"
fi

# Wait for master to be ready
echo "Waiting for master to be ready..."
until PGPASSWORD=secure_password pg_isready -h pg-master -U replication_user -p 5432; do
    sleep 2
done

# Perform base backup WITHOUT -R flag
echo "Starting base backup from master..."
PGPASSWORD=secure_password pg_basebackup \
  -h pg-master \
  -U replication_user \
  -p 5432 \
  -D "$PGDATA" \
  -Fp \
  -Xs \
  -P

# Create standby.signal
echo "Creating standby.signal..."
touch "$PGDATA/standby.signal"

# Create proper postgresql.auto.conf
echo "Creating postgresql.auto.conf for $app_name..."
cat > "$PGDATA/postgresql.auto.conf" << EOF
# Replication configuration
primary_conninfo = 'application_name=$app_name user=replication_user password=secure_password host=pg-master port=5432'
primary_slot_name = '$slot_name'
