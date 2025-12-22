# Read/Write Replica Spring Boot example

Скелет проекта на Java 21 + Spring Boot 3.4 с конфигурацией master/replica PostgreSQL и Liquibase.

**Что включено**
- Maven project (Java 21, Spring Boot 3.4)
- Routing DataSource (master vs replica). Маршрутизация основана на `@Transactional(readOnly = true)` — read -> replica, write -> master.
- Liquibase, настроенный на использование master datasource (через @LiquibaseDataSource). Миграции выполняются на master — они попадут на replica через PostgreSQL репликацию.
- Docker Compose с двумя сервисами: `db-master` и `db-replica`, инициализационные скрипты для настройки streaming replication.
- Пример REST API: POST /api/users (write), GET /api/users (read)

**Важно:** Нельзя запускать Liquibase непосредственно на реплике, потому что реплики обычно настроены в режиме только для чтения и применяют изменения через репликацию WAL с мастера. Поэтому мы выполняем миграции на мастере; replica получает изменения автоматически.

## Как запустить

1. Запустить Docker Compose:
   ```
   docker compose up --build
   ```
   Это создаст `db-master` и `db-replica`.

2. Запустить приложение:
   ```
   mvn spring-boot:run
   ```
   или собрать jar:
   ```
   mvn package
   java -jar target/read-write-replica-0.0.1-SNAPSHOT.jar
   ```

3. Примеры:
   - POST http://localhost:8080/api/users  with body `{"name":"Bob"}`
   - GET  http://localhost:8080/api/users

Replica может немного отставать — это нормально.

