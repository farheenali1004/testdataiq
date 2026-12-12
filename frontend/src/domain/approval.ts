import type { ExtractedRule, PlanRule } from '../api/types'

/**
 * Human approval, held in the browser only. The backend cannot verify who approved a plan, so nothing
 * here is an enforcement point. It decides when the Generate button may be enabled in this session.
 */

/** The requirement text the analysis was run on. Trimmed, so whitespace-only edits do not count. */
export interface AnalysedInput {
  requirements: string
}

/** A plan the user approved, tied to the analysis it came from. */
export interface ApprovedPlan {
  analysisId: number
  rules: PlanRule[]
}

/** The rules the backend extracted, in the shape POST /api/generate expects. Extra fields are dropped. */
export function planFromAnalysis(rules: ExtractedRule[]): PlanRule[] {
  return rules.map((rule) => ({ field: rule.field, operator: rule.operator, value: rule.value }))
}

/** True when the requirements were edited after the analysis ran. */
export function isAnalysisStale(currentRequirements: string, analysed: AnalysedInput): boolean {
  return currentRequirements.trim() !== analysed.requirements
}

/**
 * True only for an approval given for this analysis, while the requirements still match it.
 * Any later edit makes the approval stop counting, even before the UI clears it.
 */
export function isPlanApproved(
  approval: ApprovedPlan | null,
  analysisId: number | null,
  analysed: AnalysedInput | null,
  currentRequirements: string,
): boolean {
  if (approval === null || analysisId === null || analysed === null) return false
  return approval.analysisId === analysisId && !isAnalysisStale(currentRequirements, analysed)
}
