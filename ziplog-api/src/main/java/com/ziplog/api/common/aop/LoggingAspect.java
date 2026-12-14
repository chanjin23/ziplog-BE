package com.ziplog.api.common.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.stereotype.Component;

/**
 * controller·service 호출과 걸린 시간을 남긴다 (컨벤션 §13). 컨트롤러는 info, 서비스는 debug
 */
@Slf4j
@Aspect
@Component
public class LoggingAspect {

    @Pointcut("execution(* com.ziplog.api..controller..*(..))")
    private void controllerLayer() {
    }

    @Pointcut("execution(* com.ziplog.api..service..*(..))")
    private void serviceLayer() {
    }

    @Around("controllerLayer()")
    public Object logController(ProceedingJoinPoint joinPoint) throws Throwable {
        long start = System.currentTimeMillis();
        try {
            return joinPoint.proceed();
        } finally {
            log.info("{} {}ms", joinPoint.getSignature().toShortString(), System.currentTimeMillis() - start);
        }
    }

    @Around("serviceLayer()")
    public Object logService(ProceedingJoinPoint joinPoint) throws Throwable {
        long start = System.currentTimeMillis();
        try {
            return joinPoint.proceed();
        } finally {
            log.debug("{} {}ms", joinPoint.getSignature().toShortString(), System.currentTimeMillis() - start);
        }
    }
}
