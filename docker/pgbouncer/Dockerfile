FROM postgres:17

# Устанавливаем PgBouncer в одном RUN чтобы избежать проблем с кешем
RUN set -eux; \
    apt-get update; \
    apt-get install -y pgbouncer; \
    rm -rf /var/lib/apt/lists/*; \
    echo '[databases]' > /etc/pgbouncer/pgbouncer.ini; \
    echo 'tasks = host=postgres-master port=5432 dbname=tasks' >> /etc/pgbouncer/pgbouncer.ini; \
    echo '' >> /etc/pgbouncer/pgbouncer.ini; \
    echo '[pgbouncer]' >> /etc/pgbouncer/pgbouncer.ini; \
    echo 'listen_addr = 0.0.0.0' >> /etc/pgbouncer/pgbouncer.ini; \
    echo 'listen_port = 6432' >> /etc/pgbouncer/pgbouncer.ini; \
    echo 'auth_type = trust' >> /etc/pgbouncer/pgbouncer.ini; \
    echo 'pool_mode = transaction' >> /etc/pgbouncer/pgbouncer.ini; \
    echo 'max_client_conn = 1000' >> /etc/pgbouncer/pgbouncer.ini; \
    echo 'default_pool_size = 40' >> /etc/pgbouncer/pgbouncer.ini; \
    echo 'admin_users = replication_user' >> /etc/pgbouncer/pgbouncer.ini

USER postgres
CMD ["pgbouncer", "-d", "/etc/pgbouncer/pgbouncer.ini"]
