import { workflowStatuses, type StepStatus, type WorkflowFacts } from '../domain/workflow'

const STATUS_TEXT: Record<StepStatus, string> = {
  completed: 'completed',
  current: 'current step',
  pending: 'not started',
}

/** Progress through the five workflow stages. Status is conveyed in text, not by colour alone. */
export function StepIndicator({ facts }: { facts: WorkflowFacts }) {
  const steps = workflowStatuses(facts)
  return (
    <nav className="steps" aria-label="Workflow progress">
      <ol className="steps__list">
        {steps.map((step, i) => (
          <li
            key={step.id}
            className={`steps__item steps__item--${step.status}`}
            aria-current={step.status === 'current' ? 'step' : undefined}
          >
            <span className="steps__marker" aria-hidden="true">{step.status === 'completed' ? '✓' : i + 1}</span>
            <span className="steps__label">
              {step.label}
              <span className="visually-hidden">: {STATUS_TEXT[step.status]}</span>
            </span>
          </li>
        ))}
      </ol>
    </nav>
  )
}
