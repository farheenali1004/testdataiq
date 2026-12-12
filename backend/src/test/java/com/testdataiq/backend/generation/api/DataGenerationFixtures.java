package com.testdataiq.backend.generation.api;

import com.testdataiq.backend.generation.CustomerDataGenerator;
import java.util.List;

final class DataGenerationFixtures {

    /** The approved plan from the analysis example: age 18..65, unique email, non-negative balance. */
    static List<PlanRule> approvedPlan() {
        return List.of(
                new PlanRule("age", "MIN", "18"),
                new PlanRule("age", "MAX", "65"),
                new PlanRule("email", "UNIQUE", null),
                new PlanRule("accountBalance", "MIN", "0"));
    }

    static GenerationApiRequest request(int count, long seed, String... categories) {
        return new GenerationApiRequest("Customer Registration", approvedPlan(), count, List.of(categories), seed);
    }

    static DataGenerationService service() {
        return new DataGenerationService(new CustomerDataGenerator());
    }

    private DataGenerationFixtures() {
    }
}
