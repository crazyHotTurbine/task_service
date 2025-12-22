# task_service

Скелет проекта на Java 21 + Spring Boot 3.4 с конфигурацией master/replica PostgreSQL и Liquibase.

**Что включено**
- Maven project (Java 21, Spring Boot 3.4)
- Routing DataSource (master vs replica). Маршрутизация основана на `@Transactional(readOnly = true)` — read -> replica, write -> master.
- Liquibase, настроенный на использование master datasource (через @LiquibaseDataSource). Миграции выполняются на master — они попадут на replica через PostgreSQL репликацию.
- Docker Compose с двумя сервисами: `db-master` и `db-replica` (sync и async), инициализационные скрипты для настройки streaming replication.
- Пример REST API: POST /api/users (write), GET /api/users (read)

**Важно:** Нельзя запускать Liquibase непосредственно на реплике, потому что реплики обычно настроены в режиме только для чтения и применяют изменения через репликацию WAL с мастера. Поэтому миграции выполняются на мастере; replica получает изменения автоматически.

## Как запустить

1.  В папке docker запустить скрипт start.sh (развернется кластер БД)

2. Запустить приложение:

Необходимо добавить: тесты, Patroni, Consul, MQ, cash!!!

