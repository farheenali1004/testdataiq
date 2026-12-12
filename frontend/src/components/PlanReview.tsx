import type { ExtractedRule } from '../api/types'

interface PlanReviewProps {
  rules: ExtractedRule[]
  approved: boolean
  stale: boolean
  busy: boolean
  approvalWasReset: boolean
  onApprove: () => void
  onAnalyzeAgain: () => void
}

export function PlanReview({ rules, approved, stale, busy, approvalWasReset, onApprove, onAnalyzeAgain }: PlanReviewProps) {
  const canApprove = !approved && !stale && !busy && rules.length > 0
  return (
    <section className="card" aria-labelledby="approval-heading">
      <h2 id="approval-heading">3. Review and approve the plan</h2>
      <p>
        Check the rules above. Data generation is disabled until you approve this plan.
        Approval is recorded in this browser session only; the backend does not verify it.
      </p>

      {approvalWasReset && !approved && (
        <p className="notice notice--warning" role="status">
          The previous approval was reset because the requirements changed. Review and approve the new plan.
        </p>
      )}
      <p role="status" className={approved ? 'status status--ok' : 'status'}>
        {approved ? 'Plan approved. You can generate data.' : 'Plan not approved yet.'}
      </p>

      <div className="form__actions">
        <button type="button" className="button button--primary" onClick={onApprove} disabled={!canApprove}>
          Approve plan
        </button>
        <button type="button" className="button button--secondary" onClick={onAnalyzeAgain} disabled={busy}>
          Analyze again
        </button>
      </div>
      {stale && <p className="muted">Analyze again to approve the current requirements.</p>}
    </section>
  )
}
