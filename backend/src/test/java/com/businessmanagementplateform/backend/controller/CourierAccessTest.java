package com.businessmanagementplateform.backend.controller;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a courier may call, read from the annotations of every controller: a new route without any rule, or
 * opened to him by mistake, makes this test fail.
 */
class CourierAccessTest {

    @Test
    void aCourierOnlyReachesHisDeliveriesAndHisOwnAccount() throws ClassNotFoundException {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

        Set<String> open = new TreeSet<>();
        for (var bean : scanner.findCandidateComponents(getClass().getPackageName())) {
            Class<?> controller = Class.forName(bean.getBeanClassName());
            for (Method method : controller.getDeclaredMethods()) {
                if (!AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class)) {
                    continue;
                }
                PreAuthorize rule = method.getAnnotation(PreAuthorize.class);
                if (rule == null) {
                    rule = controller.getAnnotation(PreAuthorize.class);
                }
                if (rule == null || rule.value().contains("COURIER")) {
                    open.add(controller.getSimpleName() + "." + method.getName());
                }
            }
        }

        assertThat(open).containsExactly(
                "AuthController.changePassword", "AuthController.login", "AuthController.logout", "AuthController.me",
                "DeliveryController.complete", "DeliveryController.findAll", "DeliveryController.start");
    }
}
