package com.testdataiq.backend.validation;

import java.math.BigDecimal;
import java.util.List;

/** Test helpers for building customer rows and rule sets. */
final class CustomerFixtures {

    private CustomerFixtures() {
    }

    /** A row that satisfies every field's basic constraints. */
    static CustomerRecord validCustomer() {
        return new CustomerRecord("1001", "Ada Lovelace", 30, "ada@example.com",
                "5551234567", new BigDecimal("250.00"));
    }

    static CustomerRecord customer(String customerId, String customerName, Integer age, String email,
                                   String mobileNumber, String accountBalance) {
        return new CustomerRecord(customerId, customerName, age, email, mobileNumber,
                accountBalance == null ? null : new BigDecimal(accountBalance));
    }

    /** Rule set for the given rules. Fails the test if the rules are contradictory. */
    static RuleSet rules(Rule... rules) {
        return RuleSet.of(List.of(rules));
    }

    static List<CustomerRecord> rows(CustomerRecord... records) {
        return List.of(records);
    }
}
