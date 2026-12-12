import type { AnalysisResponse, ToolInvocation } from '../api/types'

interface AnalysisPanelProps {
  result: AnalysisResponse
  stale: boolean
}

function ListOrNone({ items, empty }: { items: string[]; empty: string }) {
  if (items.length === 0) return <p className="muted">{empty}</p>
  return (
    <ul className="list">
      {items.map((item, i) => (
        <li key={`${i}-${item}`}>{item}</li>
      ))}
    </ul>
  )
}

function describeInvocation(invocation: ToolInvocation): string {
  const outcome = invocation.outcome === 'SUCCESS' ? 'succeeded' : 'failed'
  return invocation.detail ? `${invocation.tool} ${outcome}: ${invocation.detail}` : `${invocation.tool} ${outcome}`
}

/**
 * Shows what the backend reports. MCP usage comes only from mcp.invocations, which the backend records
 * for real tool calls. Nothing here infers that a tool was used.
 */
export function AnalysisPanel({ result, stale }: AnalysisPanelProps) {
  const { mcp, scenarioSummary } = result
  const successes = mcp.invocations.filter((i) => i.outcome === 'SUCCESS').length
  const failures = mcp.invocations.length - successes

  return (
    <section className="card" aria-labelledby="analysis-heading">
      <h2 id="analysis-heading">2. AI analysis</h2>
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
        <div className="table-wrap">
          <table className="table">
            <caption className="visually-hidden">Rules extracted from the requirements</caption>
            <thead>
              <tr>
                <th scope="col">Rule</th>
                <th scope="col">Field</th>
                <th scope="col">Operator</th>
                <th scope="col">Value</th>
                <th scope="col">Meaning</th>
              </tr>
            </thead>
            <tbody>
              {result.rules.map((rule) => (
                <tr key={rule.ruleId}>
                  <td>{rule.ruleId}</td>
                  <td>{rule.field}</td>
                  <td>{rule.operator}</td>
                  <td>{rule.value ?? '—'}</td>
                  <td>{rule.description}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <div className="grid-2">
        <div>
          <h3>Unsupported requirements</h3>
          <ListOrNone items={result.unsupportedRequirements} empty="None reported." />
        </div>
        <div>
          <h3>Clarification questions</h3>
          <ListOrNone items={result.clarificationQuestions} empty="None." />
        </div>
      </div>

      <h3>Warnings</h3>
      <ListOrNone items={result.warnings} empty="None." />

      <h3>Scenario summary</h3>
      <p>
        {scenarioSummary.totalScenarios} feasible scenarios:{' '}
        {Object.entries(scenarioSummary.byCategory)
          .map(([category, count]) => `${category.toLowerCase()} ${count}`)
          .join(', ')}
      </p>
      {scenarioSummary.infeasible.length > 0 && (
        <>
          <p className="muted">Scenarios the planner cannot produce for these rules:</p>
          <ul className="list">
            {scenarioSummary.infeasible.map((item) => (
              <li key={item.scenarioId}>{item.name}: {item.reason}</li>
            ))}
          </ul>
        </>
      )}

      <h3>MCP tool usage</h3>
      {mcp.status === 'USED' ? (
        <p>
          The backend reports {mcp.invocations.length} MCP tool call(s): {successes} succeeded
          {failures > 0 ? `, ${failures} failed` : ''}.
        </p>
      ) : (
        <p className="muted">The backend reports no MCP tool calls for this analysis.</p>
      )}
      {mcp.invocations.length > 0 && <ListOrNone items={mcp.invocations.map(describeInvocation)} empty="" />}
    </section>
  )
}
