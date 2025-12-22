#!/bin/bash

set -e

# Автоматическое определение имени сети
COMPOSE_PROJECT_NAME=$(basename "$(pwd)")
NETWORK_NAME="${COMPOSE_PROJECT_NAME}_postgres-net"

# Если сеть не найдена, попробуем альтернативные имена
if ! docker network inspect "$NETWORK_NAME" >/dev/null 2>&1; then
    echo "Network $NETWORK_NAME not found, searching for alternatives..."
    FOUND_NETWORK=$(docker network ls --format "table {{.Name}}" | grep -E "(postgres|bouncer)" | head -1)
    
    if [ -n "$FOUND_NETWORK" ]; then
        NETWORK_NAME="$FOUND_NETWORK"
        echo "Using network: $NETWORK_NAME"
    else
        echo "Available networks:"
        docker network ls
        echo "Please specify network name manually:"
        read -r NETWORK_NAME
    fi
fi

PGHOST=localhost
PGPORT=6432
PGUSER=replication_user
PGPASSWORD=secure_password

echo "Using network: $NETWORK_NAME"

# Функция для выполнения запросов через Docker
execute_query() {
    local query="$1"
    
    docker run --rm -i \
        --network="$NETWORK_NAME" \
        -e PGPASSWORD="$PGPASSWORD" \
        postgres:17 psql \
        -h pgbouncer -p 6432 \
        -U "$PGUSER" \
        -d pgbouncer \
        -c "$query"
}

echo "=== Testing PgBouncer Connection ==="
if execute_query "SELECT 1 AS connection_test;" 2>/dev/null | grep -q "1"; then
    echo "✅ Connection successful"
else
    echo "❌ Connection failed - checking services..."
    
    # Проверим статус сервисов
    echo "=== Docker Compose Status ==="
    docker-compose ps
    
    echo "=== Checking PgBouncer Logs ==="
    docker-compose logs pgbouncer | tail -10
    
    exit 1
fi

echo -e "\n=== PgBouncer Version ==="
execute_query "SHOW VERSION;"

echo -e "\n=== Databases Status ==="
execute_query "SHOW DATABASES;"

echo -e "\n=== Pool Statistics ==="
execute_query "SHOW POOLS;"

echo -e "\n=== Total Stats ==="
execute_query "SHOW STATS;"

echo -e "\n=== Active Connections ==="
echo "Clients:"
execute_query "SHOW CLIENTS;"
echo -e "\nServers:"
execute_query "SHOW SERVERS;"