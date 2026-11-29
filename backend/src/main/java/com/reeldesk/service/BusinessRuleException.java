package com.reeldesk.service;

import java.util.List;

/** A request that is well-formed but breaks a business rule, e.g. publishing a title with no episodes. */
public class BusinessRuleException extends RuntimeException {

    private final List<String> violations;

    public BusinessRuleException(String message, List<String> violations) {
        super(message);
        this.violations = List.copyOf(violations);
    }

    public List<String> getViolations() {
        return violations;
    }
}
