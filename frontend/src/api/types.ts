// Mirrors the backend DTOs exactly (AnalysisResult, GenerationApiRequest, GenerationApiResponse and the
// shared error body). Keep in sync with docs/API_CONTRACT.md; the backend is the source of truth.

export const SCENARIO_CATEGORIES = ['POSITIVE', 'NEGATIVE', 'BOUNDARY'] as const
export type ScenarioCategory = (typeof SCENARIO_CATEGORIES)[number]

// ---- POST /api/analysis/requirements ------------------------------------------------

export interface AnalysisRequest {
  requirements: string
}

export interface ExtractedRule {
  ruleId: string
  field: string
  operator: string
  value: string | null
  description: string
}

export interface ScenarioItem {
  id: string
  name: string
  category: string
  expectedResult: string
  targetRuleId: string | null
  targetField: string | null
}

export interface InfeasibleItem {
  scenarioId: string
  name: string
  reason: string
}

export interface ScenarioSummary {
  totalScenarios: number
  byCategory: Record<string, number>
  scenarios: ScenarioItem[]
  infeasible: InfeasibleItem[]
}

export interface ToolInvocation {
  tool: string
  outcome: string // SUCCESS or ERROR
  detail: string | null
}

export interface McpStatus {
  status: 'USED' | 'NOT_USED'
  toolsAvailable: string[]
  invocations: ToolInvocation[]
}

/** A knowledge passage that was placed in the LLM prompt. similarityScore is null when not reported. */
export interface RagSource {
  sourceId: string
  documentName: string
  chunkIndex: number
  similarityScore: number | null
}

/** Reference knowledge status. Problems are reported in warnings, not here. */
export type RagStatusValue =
  | 'RETRIEVED'
  | 'NO_MATCHES'
  | 'CONTEXT_LIMIT'
  | 'INDEX_UNAVAILABLE'
  | 'RETRIEVAL_FAILED'
  | 'EMPTY_QUERY'

export interface RagStatus {
  status: RagStatusValue
  sources: RagSource[]
}

export interface AnalysisResponse {
  datasetName: string
  rules: ExtractedRule[]
  scenarioSummary: ScenarioSummary
  unsupportedRequirements: string[]
  clarificationQuestions: string[]
  warnings: string[]
  mcp: McpStatus
  model: string
  /** Added in Milestone 9. Optional so responses from older backends still type-check. */
  rag?: RagStatus
}

// ---- POST /api/generate ---------------------------------------------------------------

/** One rule of an approved plan. value is omitted or null for operators that take no argument. */
export interface PlanRule {
  field: string
  operator: string
  value: string | null
}

export interface GenerateRequest {
  datasetName: string
  rules: PlanRule[]
  recordCount: number
  categories: ScenarioCategory[]
  seed: number
}

export interface RuleItem {
  ruleId: string
  field: string
  operator: string
  value: string | null
  description: string
}

export interface RecordRow {
  index: number
  scenarioId: string
  category: string
  expectedResult: string
  targetRuleId: string | null
  targetField: string | null
  scenarioMatch: 'MATCH' | 'MISMATCH'
  actualValid: boolean
  violatedRuleIds: string[]
  violationMessages: string[]
  mismatchReason: string | null
  customerId: string | null
  customerName: string | null
  age: number | null
  email: string | null
  mobileNumber: string | null
  accountBalance: string | null
}

export interface UncoveredItem {
  scenarioId: string
  name: string
  reason: string
}

export interface Coverage {
  complete: boolean
  feasibleScenarios: number
  coveredScenarios: number
  uncovered: UncoveredItem[]
}

export interface MismatchItem {
  index: number
  scenarioId: string
  expectedResult: string
  violatedRuleIds: string[]
  reason: string
}

export interface GenerationSummary {
  totalRecords: number
  validRecords: number
  invalidRecords: number
  matchedRecords: number
  mismatchedRecords: number
  recordsByCategory: Record<string, number>
  violationsByRuleId: Record<string, number>
}

export interface GenerateResponse {
  datasetName: string
  recordCount: number
  seed: number
  categories: ScenarioCategory[]
  summary: GenerationSummary
  rules: RuleItem[]
  records: RecordRow[]
  coverage: Coverage
  mismatches: MismatchItem[]
  provenance: { usesLlm: boolean; usesMcp: boolean; generator: string }
}

// ---- Error body (all endpoints) -------------------------------------------------------

export interface ApiErrorBody {
  error: string
  message: string
  details: string[]
}
