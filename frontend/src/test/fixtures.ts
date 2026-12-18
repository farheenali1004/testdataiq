import type { AnalysisResponse, GenerateResponse } from '../api/types'

/** Analysis response shaped like the backend's AnalysisResult (see docs/API_CONTRACT.md). */
export function analysisFixture(overrides: Partial<AnalysisResponse> = {}): AnalysisResponse {
  return {
    datasetName: 'Customer Registration',
    rules: [
      { ruleId: 'R1', field: 'age', operator: 'BETWEEN', value: '18,65', description: 'Customer age must be between 18 and 65' },
      { ruleId: 'R2', field: 'email', operator: 'UNIQUE', value: null, description: 'Email must be unique' },
      { ruleId: 'R3', field: 'accountBalance', operator: 'MIN', value: '0', description: 'Account balance cannot be negative' },
    ],
    scenarioSummary: {
      totalScenarios: 2,
      byCategory: { POSITIVE: 1, BOUNDARY: 1 },
      scenarios: [
        { id: 'S1', name: 'Valid age', category: 'POSITIVE', expectedResult: 'VALID', targetRuleId: 'R1', targetField: 'age' },
        { id: 'S2', name: 'Age at minimum', category: 'BOUNDARY', expectedResult: 'VALID', targetRuleId: 'R1', targetField: 'age' },
      ],
      infeasible: [],
    },
    unsupportedRequirements: [],
    clarificationQuestions: [],
    warnings: [],
    mcp: {
      status: 'USED',
      toolsAvailable: ['get_supported_schema', 'get_boundary_values'],
      invocations: [{ tool: 'get_supported_schema', outcome: 'SUCCESS', detail: null }],
    },
    model: 'anthropic/claude-haiku-4.5',
    rag: { status: 'NO_MATCHES', sources: [] },
    ...overrides,
  }
}

/** Generation response shaped like the backend's GenerationApiResponse. */
export function generationFixture(overrides: Partial<GenerateResponse> = {}): GenerateResponse {
  return {
    datasetName: 'Customer Registration',
    recordCount: 2,
    seed: 42,
    categories: ['POSITIVE', 'BOUNDARY'],
    summary: {
      totalRecords: 2,
      validRecords: 1,
      invalidRecords: 1,
      matchedRecords: 1,
      mismatchedRecords: 1,
      recordsByCategory: { POSITIVE: 1, BOUNDARY: 1 },
      violationsByRuleId: { R1: 1 },
    },
    rules: [{ ruleId: 'R1', field: 'age', operator: 'BETWEEN', value: '18,65', description: 'Customer age must be between 18 and 65' }],
    records: [
      {
        index: 0, scenarioId: 'S1', category: 'POSITIVE', expectedResult: 'VALID', targetRuleId: 'R1', targetField: 'age',
        scenarioMatch: 'MATCH', actualValid: true, violatedRuleIds: [], violationMessages: [], mismatchReason: null,
        customerId: 'C-001', customerName: 'Asha Rao', age: 30, email: 'asha@example.com', mobileNumber: '9000000001', accountBalance: '100.00',
      },
      {
        index: 1, scenarioId: 'S2', category: 'BOUNDARY', expectedResult: 'VALID', targetRuleId: 'R1', targetField: 'age',
        scenarioMatch: 'MISMATCH', actualValid: false, violatedRuleIds: ['R1'], violationMessages: ['age out of range'], mismatchReason: 'Expected VALID but rule R1 was violated',
        customerId: 'C-002', customerName: 'Ben Cole', age: 17, email: 'ben@example.com', mobileNumber: '9000000002', accountBalance: '0.00',
      },
    ],
    coverage: {
      complete: false,
      feasibleScenarios: 2,
      coveredScenarios: 1,
      uncovered: [{ scenarioId: 'S3', name: 'Negative balance', reason: 'No record generated for this scenario' }],
    },
    mismatches: [
      { index: 1, scenarioId: 'S2', expectedResult: 'VALID', violatedRuleIds: ['R1'], reason: 'Expected VALID but rule R1 was violated' },
    ],
    provenance: { usesLlm: false, usesMcp: false, generator: 'CustomerDataGenerator' },
    ...overrides,
  }
}
