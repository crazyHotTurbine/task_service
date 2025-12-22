#!/bin/bash
set -e

echo "=== Stop PostgreSQL Cluster ==="

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

log() {
    echo -e "${GREEN}[INFO]${NC} $1"
}

warn() {
    echo -e "${YELLOW}[WARN]${NC} $1"
}

# Stop Docker containers
log "Stopping Docker containers..."
docker compose down -v

# Remove data directories with sudo
log "Cleaning up data directories..."
if [ -d "pg_data/" ]; then
    echo "Removing pg_data/ directory (requires sudo)..."
    sudo rm -rf pg_data/
    log "Removed pg_data/"
else
    log "pg_data/ directory not found, skipping"
fi

# Remove any other temporary directories
if [ -d "data/" ]; then
    sudo rm -rf data/
    log "Removed data/"
fi

log "Cluster stopped and cleaned up successfully!"
