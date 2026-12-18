import type { AnalysisResponse, ToolInvocation } from '../api/types'

function List({ items }: { items: string[] }) {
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

/** How many review notes the analysis carries. Empty sections are not shown, so this decides whether any are. */
export function countNotes(result: AnalysisResponse): number {
  return result.unsupportedRequirements.length + result.clarificationQuestions.length + result.warnings.length
}

/**
 * Notes the reviewer should read, plus the MCP usage the backend reports. MCP usage comes only from
 * mcp.invocations, which the backend records for real tool calls. Nothing here infers that a tool was used.
 */
export function AnalysisDetails({ result }: { result: AnalysisResponse }) {
  const { mcp, unsupportedRequirements, clarificationQuestions, warnings } = result
  const successes = mcp.invocations.filter((i) => i.outcome === 'SUCCESS').length
  const failures = mcp.invocations.length - successes

  return (
    <section className="card" aria-labelledby="analysis-details-heading">
      <h2 id="analysis-details-heading">Analysis details</h2>

      {unsupportedRequirements.length > 0 && (
        <div className="notice notice--warning">
          <h3>Unsupported requirements</h3>
          <List items={unsupportedRequirements} />
        </div>
      )}
      {clarificationQuestions.length > 0 && (
        <div className="notice notice--warning">
          <h3>Clarification questions</h3>
          <List items={clarificationQuestions} />
        </div>
      )}
      {warnings.length > 0 && (
        <div className="notice notice--warning">
          <h3>Warnings</h3>
          <List items={warnings} />
        </div>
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
      {mcp.invocations.length > 0 && <List items={mcp.invocations.map(describeInvocation)} />}
    </section>
  )
}
