package com.example.readwritereplica.config;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.Optional;

@Aspect
@Component
@Order(0)
@Slf4j
public class TransactionalDataSourceAspect {

    /**
     * Основной метод перехвата для @Transactional
     */
    @Around("@within(org.springframework.transaction.annotation.Transactional) || " +
            "@annotation(org.springframework.transaction.annotation.Transactional)")
    public Object aroundTransactionalMethod(ProceedingJoinPoint joinPoint) throws Throwable {

        Optional<Transactional> transactionalAnnotation = findTransactionalAnnotation(joinPoint);

        if (transactionalAnnotation.isEmpty()) {
            log.debug("No @Transactional annotation found, using MASTER as default");
            return executeWithMaster(joinPoint);
        }

        String methodName = getMethodName(joinPoint);
        boolean isReadOnly = transactionalAnnotation.get().readOnly();

        DataSourceContextHolder.DataSourceType previousDataSource = DataSourceContextHolder.getDataSourceType();

        try {
            if (isReadOnly) {
                DataSourceContextHolder.setReplica("Read-only transaction: " + methodName);
                log.debug("Routing to REPLICA for read-only transaction: {}", methodName);
            } else {
                DataSourceContextHolder.setMaster("Write transaction: " + methodName);
                log.debug("Routing to MASTER for write transaction: {}", methodName);
            }

            return joinPoint.proceed();

        } finally {
            restorePreviousContext(previousDataSource);
        }
    }

    /**
     * Поиск аннотации @Transactional по правильной иерархии:
     * 1. Сначала проверяем метод
     * 2. Потом проверяем класс
     * 3. Если не найдено, возвращаем null
     */
    private Optional<Transactional> findTransactionalAnnotation(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        Class<?> targetClass = joinPoint.getTarget().getClass();

        log.debug("Looking for @Transactional annotation for method: {} in class: {}",
                method.getName(), targetClass.getSimpleName());

        Transactional methodAnnotation = AnnotationUtils.findAnnotation(method, Transactional.class);
        if (methodAnnotation != null) {
            log.debug("Found @Transactional on method: {}", method.getName());
            return Optional.of(methodAnnotation);
        }

        Transactional classAnnotation = AnnotationUtils.findAnnotation(targetClass, Transactional.class);
        if (classAnnotation != null) {
            log.debug("Found @Transactional on class: {}", targetClass.getSimpleName());
            return Optional.of(classAnnotation);
        }

        for (Class<?> interfaceClass : targetClass.getInterfaces()) {
            try {
                Method interfaceMethod = interfaceClass.getMethod(method.getName(), method.getParameterTypes());
                Transactional interfaceAnnotation = AnnotationUtils.findAnnotation(interfaceMethod, Transactional.class);
                if (interfaceAnnotation != null) {
                    log.debug("Found @Transactional on interface method: {}", interfaceMethod.getName());
                    return Optional.of(interfaceAnnotation);
                }
            } catch (NoSuchMethodException e) {
            }
        }

        log.debug("No @Transactional annotation found for method: {}", method.getName());
        return Optional.empty();
    }

    /**
     * Выполнение с принудительным использованием MASTER (когда аннотации нет)
     */
    private Object executeWithMaster(ProceedingJoinPoint joinPoint) throws Throwable {
        DataSourceContextHolder.DataSourceType previousDataSource = DataSourceContextHolder.getDataSourceType();

        try {
            DataSourceContextHolder.setMaster("No transaction annotation: " + getMethodName(joinPoint));
            return joinPoint.proceed();
        } finally {
            restorePreviousContext(previousDataSource);
        }
    }

    /**
     * Восстановление предыдущего контекста DataSource
     */
    private void restorePreviousContext(DataSourceContextHolder.DataSourceType previousDataSource) {
        if (previousDataSource != null) {
            DataSourceContextHolder.setDataSourceType(previousDataSource, "Restoring previous context");
        } else {
            DataSourceContextHolder.clear();
        }
    }

    /**
     * Получение читаемого имени метода
     */
    private String getMethodName(ProceedingJoinPoint joinPoint) {
        return joinPoint.getSignature().getDeclaringType().getSimpleName() +
                "." + joinPoint.getSignature().getName();
    }
}