#!/bin/bash

# Тест подключения к мастеру через PgBouncer
echo "Testing master connection..."
psql -h localhost -p 6432 -U replication_user -d tasks_write -c "SELECT pg_is_in_recovery(), current_setting('server_version');"

# Тест подключения к репликам
echo -e "\nTesting replica connections..."
psql -h localhost -p 6432 -U replication_user -d tasks_read -c "SELECT pg_is_in_recovery(), current_setting('server_version');"