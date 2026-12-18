import type { AnalysisResponse } from '../api/types'
import { constraintLabel, ruleValueLabel } from '../domain/ruleDisplay'
import { RetrievedKnowledge } from './RetrievedKnowledge'

interface AnalysisPanelProps {
  result: AnalysisResponse
  stale: boolean
}

/** The rules the AI extracted, one row each: field, constraint, value and a plain-language explanation. */
export function AnalysisPanel({ result, stale }: AnalysisPanelProps) {
  return (
    <section id="step-analysis" className="card" aria-labelledby="analysis-heading">
      <p className="eyebrow">Step 2</p>
      <h2 id="analysis-heading" tabIndex={-1}>AI analysis</h2>
      <p className="muted">Model: <code>{result.model}</code></p>
      {stale && (
        <p className="notice notice--warning" role="status">
          The requirements changed after this analysis. These results may be out of date. Analyze again to review the current plan.
        </p>
      )}

      <h3>Extracted rules</h3>
      {result.rules.length === 0 ? (
        <p className="muted">No rules were extracted.</p>
      ) : (
        <div className="table-wrap" role="region" aria-label="Extracted rules" tabIndex={0}>
          <table className="table table--rules">
            <caption className="visually-hidden">Rules extracted from the requirements</caption>
            <thead>
              <tr>
                <th scope="col">Rule</th>
                <th scope="col">Field</th>
                <th scope="col">Constraint</th>
                <th scope="col">Value</th>
                <th scope="col">Explanation</th>
              </tr>
            </thead>
            <tbody>
              {result.rules.map((rule) => (
                <tr key={rule.ruleId}>
                  <td>{rule.ruleId}</td>
                  <td><code>{rule.field}</code></td>
                  <td>{constraintLabel(rule.operator)}</td>
                  <td>{ruleValueLabel(rule.operator, rule.value)}</td>
                  <td className="table__wrap">{rule.description}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <RetrievedKnowledge rag={result.rag} />
    </section>
  )
}
