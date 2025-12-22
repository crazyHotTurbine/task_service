#!/bin/bash
set -e
echo "=== Starting master initialization ==="
cp /docker-config/postgresql.conf /var/lib/postgresql/data/
cp /docker-config/pg_hba.conf /var/lib/postgresql/data/
chown postgres:postgres /var/lib/postgresql/data/*.conf
pg_ctl -D "$PGDATA" -m fast -w restart
sleep 5
psql -v ON_ERROR_STOP=0 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<-EOSQL
    DO \$\$
    BEGIN
        IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'replication_user') THEN
            CREATE USER replication_user WITH REPLICATION PASSWORD 'secure_password';
        END IF;
    END
    \$\$;
    SELECT pg_create_physical_replication_slot('sync_replica_slot') WHERE NOT EXISTS (
        SELECT 1 FROM pg_replication_slots WHERE slot_name = 'sync_replica_slot'
    );
    SELECT pg_create_physical_replication_slot('async_replica_slot') WHERE NOT EXISTS (
        SELECT 1 FROM pg_replication_slots WHERE slot_name = 'async_replica_slot'
    );
    SHOW synchronous_standby_names;
    SELECT slot_name, active FROM pg_replication_slots;
EOSQL
echo "=== Master initialization completed successfully ==="
