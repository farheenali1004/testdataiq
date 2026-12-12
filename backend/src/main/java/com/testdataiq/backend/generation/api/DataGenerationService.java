package com.testdataiq.backend.generation.api;

import com.testdataiq.backend.generation.CustomerDataGenerator;
import com.testdataiq.backend.generation.GenerationError;
import com.testdataiq.backend.generation.GenerationException;
import com.testdataiq.backend.generation.GenerationRequest;
import com.testdataiq.backend.generation.GenerationResult;
import com.testdataiq.backend.generation.ScenarioCategory;
import com.testdataiq.backend.validation.ContradictoryRulesException;
import com.testdataiq.backend.validation.InvalidRuleException;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleParser;
import com.testdataiq.backend.validation.RuleSet;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Turns an approved rule plan into generated records using the existing Java engines.
 *
 * <p>This service depends only on the generator. It has no dependency on the LLM gateway or on MCP
 * tools, so data generation never calls them. The plan is validated again here: the frontend is not trusted.
 */
@Service
public class DataGenerationService {

    static final int MAX_RULES = 50;
    static final int MAX_DATASET_NAME_LENGTH = 120;
    static final String DEFAULT_DATASET_NAME = "Untitled dataset";

    private final CustomerDataGenerator generator;

    public DataGenerationService(CustomerDataGenerator generator) {
        this.generator = Objects.requireNonNull(generator, "generator must not be null");
    }

    public GenerationApiResponse generate(GenerationApiRequest request) {
        if (request == null) {
            throw new GenerationApiException(ApiErrorCode.MALFORMED_REQUEST, "the request body is required");
        }
        String name = datasetName(request.datasetName());
        RuleSet ruleSet = ruleSet(request.rules());
        int count = recordCount(request.recordCount());
        Set<ScenarioCategory> categories = categories(request.categories());
        long seed = seed(request.seed());

        GenerationResult result;
        try {
            result = generator.generate(new GenerationRequest(ruleSet, count, seed, categories));
        } catch (GenerationException e) {
            throw translate(e);
        }
        return GenerationApiResponse.from(name, categories, result);
    }

    // ---- Validation of each part of the request ----------------------------------

    static String datasetName(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_DATASET_NAME;
        }
        String name = raw.strip();
        if (name.length() > MAX_DATASET_NAME_LENGTH) {
            throw new GenerationApiException(ApiErrorCode.INVALID_DATASET_NAME,
                    "datasetName must be at most " + MAX_DATASET_NAME_LENGTH + " characters (got " + name.length() + ")");
        }
        return name;
    }

    /** Every rule goes through the existing parser; all problems are reported, none discarded. */
    static RuleSet ruleSet(List<PlanRule> plan) {
        if (plan == null || plan.isEmpty()) {
            throw new GenerationApiException(ApiErrorCode.MISSING_RULE_PLAN,
                    "rules: an approved rule plan with at least one rule is required");
        }
        if (plan.size() > MAX_RULES) {
            throw new GenerationApiException(ApiErrorCode.RULE_PLAN_TOO_LARGE,
                    "rules: at most " + MAX_RULES + " rules are accepted (got " + plan.size() + ")");
        }
        List<Rule> parsed = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < plan.size(); i++) {
            PlanRule rule = plan.get(i);
            if (rule == null) {
                problems.add("rules[" + i + "] is null");
                continue;
            }
            String value = rule.value() == null || rule.value().isBlank() ? null : rule.value().strip();
            try {
                parsed.add(RuleParser.parse(rule.field(), rule.operator(), value));
            } catch (InvalidRuleException e) {
                problems.add("rules[" + i + "]: " + e.getMessage());
            }
        }
        if (!problems.isEmpty()) {
            throw new GenerationApiException(ApiErrorCode.INVALID_RULES,
                    problems.size() + " of " + plan.size() + " rules were rejected.", problems);
        }
        try {
            return RuleSet.of(parsed);
        } catch (ContradictoryRulesException e) {
            throw new GenerationApiException(ApiErrorCode.CONTRADICTORY_RULES,
                    "The rules contradict each other, so no record can satisfy them all.",
                    e.conflicts().stream().map(Object::toString).toList());
        }
    }

    static int recordCount(Integer count) {
        if (count == null) {
            throw new GenerationApiException(ApiErrorCode.INVALID_RECORD_COUNT,
                    "recordCount is required (an integer from "
                            + GenerationRequest.MIN_RECORD_COUNT + " to " + GenerationRequest.MAX_RECORD_COUNT + ")");
        }
        if (count < GenerationRequest.MIN_RECORD_COUNT || count > GenerationRequest.MAX_RECORD_COUNT) {
            throw new GenerationApiException(ApiErrorCode.INVALID_RECORD_COUNT,
                    "recordCount must be between " + GenerationRequest.MIN_RECORD_COUNT + " and "
                            + GenerationRequest.MAX_RECORD_COUNT + " (got " + count + ")");
        }
        return count;
    }

    /** Names are case-sensitive and must match exactly. Duplicates are collapsed. */
    static Set<ScenarioCategory> categories(List<String> names) {
        if (names == null || names.isEmpty()) {
            throw new GenerationApiException(ApiErrorCode.INVALID_CATEGORIES,
                    "categories: at least one of POSITIVE, NEGATIVE, BOUNDARY is required");
        }
        Set<ScenarioCategory> out = EnumSet.noneOf(ScenarioCategory.class);
        for (String name : names) {
            try {
                out.add(ScenarioCategory.parse(name));
            } catch (GenerationException e) {
                throw new GenerationApiException(ApiErrorCode.INVALID_CATEGORIES,
                        "Unsupported scenario category '" + name + "'.",
                        List.of("Supported categories (case-sensitive): POSITIVE, NEGATIVE, BOUNDARY"));
            }
        }
        return out;
    }

    static long seed(Long seed) {
        if (seed == null) {
            throw new GenerationApiException(ApiErrorCode.INVALID_SEED,
                    "seed is required (a 64-bit integer; the same seed gives the same output)");
        }
        return seed;
    }

    // ---- Engine errors ------------------------------------------------------------

    static GenerationApiException translate(GenerationException e) {
        GenerationError error = e.error();
        ApiErrorCode code = switch (error.code()) {
            case INVALID_RECORD_COUNT -> ApiErrorCode.INVALID_RECORD_COUNT;
            case UNSUPPORTED_SCENARIO -> ApiErrorCode.INVALID_CATEGORIES;
            case MISSING_PARAMETER -> ApiErrorCode.MALFORMED_REQUEST;
            case IMPOSSIBLE_CONSTRAINTS -> ApiErrorCode.IMPOSSIBLE_CONSTRAINTS;
            case NO_FEASIBLE_SCENARIOS -> ApiErrorCode.NO_FEASIBLE_SCENARIOS;
            case GENERATION_FAILED -> ApiErrorCode.GENERATION_FAILED;
        };
        return new GenerationApiException(code, error.message(), error.details());
    }
}
