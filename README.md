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

КРИТИЧЕСКИЕ ПРОБЛЕМЫ:
1. TaskRepository - ФАТАЛЬНАЯ ОШИБКА в SQL
   java
   private static final String DELETE = """
   DELETE FROM tasks
   WHERE ctid IN (
   SELECT ctid FROM tasks
   WHERE AND deleted = FALSE  // <- ОШИБКА: лишний AND
   TABLESAMPLE SYSTEM (0.01)
   LIMIT ?
   FOR UPDATE SKIP LOCKED
   )
   """;
   Риск: Все запросы на удаление будут падать с SQL ошибкой.

2. DataSourceContextHolder - потенциальная утечка памяти
   java
   private static final ThreadLocal<DataSourceType> contextHolder = new ThreadLocal<>();
   private static final ThreadLocal<String> contextDescription = new ThreadLocal<>();
   Проблема: Не очищаются в фильтрах/интерцепторах. В Tomcat пуле потоков это приведет к использованию неправильного DataSource.

3. RateLimitFilter - уязвимость безопасности
   java
   private String getClientIp(HttpServletRequest request) {
   String[] headers = {"X-Forwarded-For", "Proxy-Client-IP", ...};
   for (String header : headers) {
   String ip = request.getHeader(header);
   if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
   return ip.split(",")[0].trim(); // <- ПРОБЛЕМА: доверяем заголовкам
   }
   }
   return request.getRemoteAddr();
   }
   Риск: Легко подделать IP через заголовки X-Forwarded-For. Нужна валидация trusted proxies.

⚡ ПРОБЛЕМЫ ПРОИЗВОДИТЕЛЬНОСТИ:
1. TaskMoveServiceImpl - избыточные блокировки
   java
   private void lockNeighbors(Long taskId, Long afterTaskId) {
   if (afterTaskId == null) {
   String sql = """
   SELECT id FROM tasks
   WHERE deleted = FALSE
   AND (id = ? OR id IN (
   SELECT id FROM tasks WHERE deleted = FALSE
   ORDER BY position, id LIMIT 1
   ))
   FOR UPDATE
   """;
   // Два запроса на блокировку вместо одного
   }
   }
   Проблема: При перемещении задачи блокируется больше строк чем нужно. В условиях высокой конкурентности это создаст contention.

Решение: Использовать SELECT ... FOR UPDATE SKIP LOCKED с таймаутом.

2. Нет индекса для rate_limits по window_start + client_key
   sql
   CREATE INDEX IF NOT EXISTS idx_rate_limits_window ON rate_limits(window_start);
   CREATE INDEX IF NOT EXISTS idx_rate_limits_client ON rate_limits(client_key);
   Нужен composite index:

sql
CREATE INDEX idx_rate_limits_client_window ON rate_limits(client_key, endpoint_group, window_start);
3. TaskRepository.findWithPagination - неэффективная пагинация
   java
   private static final String GET_KEYSET_PAGINATION = """
   SELECT id, name, position
   FROM tasks
   WHERE id > ? AND deleted = FALSE
   ORDER BY id ASC
   LIMIT ?
   """;
   Проблема: При большом offset будет медленно. Keyset пагинация по id может не соответствовать бизнес-логике (порядок позиций).

🧩 АРХИТЕКТУРНЫЕ ПРОБЛЕМЫ:
1. Нарушение CQRS
   java
   @Transactional(readOnly = true)
   public class TaskGetService implements com.example.readwritereplica.service.TaskGetService {
   // Но методы могут вызываться из сервисов с write транзакциями
   }
   Проблема: @Transactional(readOnly = true) на классе не гарантирует использование реплики, если метод вызывается из другой транзакции.

2. Смешение ответственности в TaskMoveServiceImpl
   Класс делает слишком много:

Расчет позиций

Блокировки

Нормализация

Обновление версий

Нарушение SRP: Следует разделить на:

PositionCalculator

LockManager

NormalizationService

3. Отсутствие Circuit Breaker для реплики
   java
   public class DataSourceRouting extends AbstractRoutingDataSource {
   // Нет fallback на master при недоступности реплики
   }
   Риск: Если реплика упала, все read-операции упадут.

📊 ПРОБЛЕМЫ С ТРАНЗАКЦИЯМИ:
1. Изоляция REPEATABLE_READ для операций перемещения
   java
   @Transactional(isolation = Isolation.REPEATABLE_READ)
   public TaskMoveResponse move(Long taskId, Long afterTaskId) {
   Проблема: REPEATABLE_READ в PostgreSQL использует snapshot isolation, что может привести к serialization failures при высокой нагрузке. Лучше использовать READ COMMITTED с правильными блокировками.

2. Нет таймаутов для транзакций
   java
   @Transactional(isolation = Isolation.REPEATABLE_READ)
   public TaskMoveResponse move(Long taskId, Long afterTaskId) {
   for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
   // Может висеть долго при lock contention
   }
   }
   Решение: Добавить @Transactional(timeout = 5).

🐛 ПРОБЛЕМЫ КОДА:
1. Уязвимость к SQL инъекции
   java
   public List<TaskResponse> findByIds(final List<Long> ids) {
   String ids_string = ids.stream()
   .map(String::valueOf)
   .collect(Collectors.joining(", "));
   String sql = String.format(GET_BY_IDS, ids_string); // ОПАСНО!
   return jdbcTemplate.query(sql, taskRowMapper);
   }
   Исправить: Использовать NamedParameterJdbcTemplate с WHERE id IN (:ids).

2. Потенциальный NPE в TaskMoveServiceImpl
   java
   private void checkAndNormalizeIfNeeded(Long afterTaskId) {
   Map<String, Object> result = results.getFirst();
   Long prevPosition = (Long) result.get("prev_pos"); // Может быть null
   Long nextPosition = (Long) result.get("next_pos");

   if (nextPosition != null && (nextPosition - prevPosition) <= MIN_GAP_FOR_NORMALIZATION) {
   // NPE если prevPosition == null
   }
   }
3. Магические числа
   java
   public static final long GAP = 1_000_000L;
   private static final long LOCK_RANGE = 1_000_000L;
   private static final int MIN_GAP_FOR_NORMALIZATION = 10;
   Вынести в конфигурацию.

🔧 РЕКОМЕНДАЦИИ ПО УЛУЧШЕНИЮ:
1. Исправить критический SQL:
   java
   private static final String DELETE = """
   DELETE FROM tasks
   WHERE ctid IN (
   SELECT ctid FROM tasks
   WHERE deleted = FALSE  // Убрать лишний AND
   TABLESAMPLE SYSTEM (0.01)
   LIMIT ?
   FOR UPDATE SKIP LOCKED
   )
   """;
2. Добавить очистку ThreadLocal:
   java
   @Component
   public class DataSourceCleanupFilter extends OncePerRequestFilter {
   @Override
   protected void doFilterInternal(HttpServletRequest request,
   HttpServletResponse response,
   FilterChain filterChain) {
   try {
   filterChain.doFilter(request, response);
   } finally {
   DataSourceContextHolder.clear(); // Важно!
   }
   }
   }
3. Оптимизировать пагинацию:
   java
   private static final String GET_KEYSET_PAGINATION = """
   SELECT id, name, position
   FROM tasks
   WHERE deleted = FALSE
   AND (position, id) > (?, ?)
   ORDER BY position, id
   LIMIT ?
   """;
4. Добавить ретраи с экспоненциальной задержкой:
   java
   private static final int[] RETRY_DELAYS = {0, 50, 150};
   // Заменить на:
   private static final BackoffPolicy BACKOFF =
   new ExponentialBackoff(50, 2.0, 1000); // max 1 сек
5. Внедрить мониторинг:
   java
   @Aspect
   @Component
   public class DataSourceMetricsAspect {
   @Around("@within(org.springframework.transaction.annotation.Transactional)")
   public Object monitorDataSource(ProceedingJoinPoint pjp) {
   long start = System.currentTimeMillis();
   DataSourceType type = DataSourceContextHolder.getDataSourceType();
   try {
   return pjp.proceed();
   } finally {
   long duration = System.currentTimeMillis() - start;
   metrics.recordQuery(type, duration, pjp.getSignature().getName());
   }
   }
   }
   📈 РЕКОМЕНДАЦИИ ПО МАСШТАБИРОВАНИЮ:
1. Кэширование:
   Добавить Redis для кэширования часто запрашиваемых задач

Кэшировать пользовательские роли

Использовать @Cacheable для get-методов

2. Асинхронные операции:
   java
   @Async
   @Transactional
   public CompletableFuture<TaskMoveResponse> moveAsync(Long taskId, Long afterTaskId) {
   return CompletableFuture.completedFuture(move(taskId, afterTaskId));
   }
3. Батчинг для cleanup:
   java
   @Scheduled(cron = "0 0 2 * * ?")
   public void cleanUp() {
   // Вместо while(true) использовать batched delete с пагинацией
   int deleted;
   do {
   deleted = taskRepository.cleanBatch(BATCH_SIZE);
   Thread.sleep(100); // Дать БД передохнуть
   } while (deleted > 0);
   }
   🎯 ВЫВОД:
   Сильные стороны проекта:

Четкое разделение на слои

Использование репликации БД

Комплексная обработка ошибок

Наличие rate-limiting

Приоритеты для исправления:

КРИТИЧЕСКО: Исправить SQL с лишним AND

ВЫСОКИЙ: Добавить очистку ThreadLocal для DataSourceContextHolder

ВЫСОКИЙ: Исправить уязвимость с IP в RateLimitFilter

СРЕДНИЙ: Оптимизировать блокировки и индексы

НИЗКИЙ: Рефакторинг для лучшей читаемости

