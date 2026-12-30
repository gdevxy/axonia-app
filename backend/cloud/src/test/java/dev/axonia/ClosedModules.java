package dev.axonia;

import java.util.Set;

import org.springframework.util.ClassUtils;

/** The modules that ship only in the hosted edition. Every dependency between the two sides points from these. */
final class ClosedModules {

    static final Set<String> NAMES = Set.of("hub", "ring", "retired", "support", "broker", "departure");

    private ClosedModules() {
    }

    /** Whether a bean's class lives in a module only the hosted edition ships. */
    static boolean owns(Object bean) {

        return NAMES.contains(ClassUtils.getUserClass(bean).getPackageName().split("\\.")[2]);
    }
}
