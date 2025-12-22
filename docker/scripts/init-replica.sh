#!/bin/bash
set -e
echo "=== Starting replica initialization for $(hostname) ==="
pg_ctl -D "$PGDATA" -m fast -w stop || true
echo "Cleaning data directory..."
rm -rf "$PGDATA"/*
if [ "$(hostname)" = "pg-sync-replica" ]; then
    app_name="sync_replica"
    slot_name="sync_replica_slot"
    echo "I am SYNC replica"
else
    app_name="async_replica" 
    slot_name="async_replica_slot"
    echo "I am ASYNC replica"
fi
echo "Waiting for master to be ready..."
until PGPASSWORD=secure_password pg_isready -h pg-master -U replication_user -p 5432; do
    sleep 2
done
echo "Starting base backup from master..."
PGPASSWORD=secure_password pg_basebackup \
  -h pg-master \
  -U replication_user \
  -p 5432 \
  -D "$PGDATA" \
  -Fp \
  -Xs \
  -P
echo "Creating standby.signal..."
touch "$PGDATA/standby.signal"
echo "Creating postgresql.auto.conf for $app_name..."
cat > "$PGDATA/postgresql.auto.conf" << EOC
primary_conninfo = 'application_name=$app_name user=replication_user password=secure_password host=pg-master port=5432'
primary_slot_name = '$slot_name'
EOC
echo "=== Replica $app_name initialization completed ==="
