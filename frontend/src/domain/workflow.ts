/** The five stages of the TestDataIQ workflow, in order. */
export const WORKFLOW_STEPS = [
  { id: 'requirements', label: 'Requirements' },
  { id: 'analysis', label: 'AI Analysis' },
  { id: 'approval', label: 'Review & Approve' },
  { id: 'generate', label: 'Generate Data' },
  { id: 'results', label: 'Results & Export' },
] as const

export type StepId = (typeof WORKFLOW_STEPS)[number]['id']
export type StepStatus = 'completed' | 'current' | 'pending'

export interface WorkflowFacts {
  analysisLoading: boolean
  /** An analysis exists and matches the requirements currently in the form. */
  analysisReady: boolean
  approved: boolean
  generated: boolean
}

/**
 * Derives each step's status from the facts the app already tracks. The current step is the first one
 * that is not finished; the final step is current (never "completed") once results exist.
 */
export function workflowStatuses(facts: WorkflowFacts): { id: StepId; label: string; status: StepStatus }[] {
  const done = [
    facts.analysisLoading || facts.analysisReady,
    facts.analysisReady,
    facts.analysisReady && facts.approved,
    facts.analysisReady && facts.approved && facts.generated,
    false,
  ]
  const current = done.findIndex((isDone) => !isDone)
  return WORKFLOW_STEPS.map((step, i) => ({
    ...step,
    status: i < current ? 'completed' : i === current ? 'current' : 'pending',
  }))
}
