#!/bin/bash
set -e

echo "=== Starting PostgreSQL Cluster and Load Test ==="

# Colors
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m'

log() {
    echo -e "${GREEN}[$(date '+%Y-%m-%d %H:%M:%S')]${NC} $1"
}

warn() {
    echo -e "${YELLOW}[WARN]${NC} $1"
}

error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

# Step 1: Start Docker containers
log "Step 1: Starting Docker containers..."
docker compose up -d

# Wait for containers to be ready
log "Waiting for containers to initialize..."
for i in {1..15}; do
    if docker compose ps | grep -q "healthy"; then
        log "Containers are healthy"
        break
    fi
    echo -n "."
    sleep 2
done
echo ""

# Step 2: Make scripts executable
log "Step 2: Setting script permissions..."
chmod +x ./scripts/create_tasks_table.sh
chmod +x ./scripts/verify_cluster.sh
chmod +x ./scripts/insert_10m_batched.sh

# Step 3: Create tasks table
log "Step 3: Creating partitioned tasks table..."
./scripts/create_tasks_table.sh

sleep 10

# Step 4: Insert data (опционально)
 log "Step 4: Starting insert data..."
 ./scripts/insert_10m_batched.sh

sleep 5

# Step 5: Verify cluster
log "Step 5: Verifying cluster status..."
./scripts/verify_cluster.sh

log "=== All steps completed successfully! ==="


