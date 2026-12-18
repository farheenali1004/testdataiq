import type { RagStatus, RagStatusValue } from '../api/types'

const STATUS_TEXT: Record<RagStatusValue, string> = {
  RETRIEVED: 'Reference passages were added to the AI prompt.',
  NO_MATCHES: 'No reference passages matched this analysis.',
  CONTEXT_LIMIT: 'Matching passages were found but did not fit in the AI prompt.',
  INDEX_UNAVAILABLE: 'The reference knowledge index is unavailable. The analysis ran without it.',
  RETRIEVAL_FAILED: 'Reference knowledge retrieval failed. The analysis ran without it.',
  EMPTY_QUERY: 'No reference query could be built from the requirements.',
}

function statusText(status: string): string {
  return STATUS_TEXT[status as RagStatusValue] ?? `Unrecognised reference knowledge status: ${status}.`
}

function scoreLabel(score: number | null): string {
  return score === null ? 'Not reported' : score.toFixed(2)
}

/**
 * Reference knowledge the backend reports for this analysis. Retrieval is information, not a problem:
 * failures are described in the analysis warnings, so this section stays neutral in tone.
 */
export function RetrievedKnowledge({ rag }: { rag: RagStatus | undefined }) {
  return (
    <section className="retrieved-knowledge" aria-labelledby="retrieved-knowledge-heading">
      <h3 id="retrieved-knowledge-heading">Retrieved knowledge</h3>

      {rag === undefined ? (
        <p className="muted">The backend did not report reference knowledge for this analysis.</p>
      ) : (
        <>
          <p>
            <span className="badge badge--info">{rag.status}</span>{' '}
            <span className="muted">{statusText(rag.status)}</span>
          </p>
          {rag.sources.length > 0 && (
            <div className="table-wrap" role="region" aria-label="Retrieved knowledge sources" tabIndex={0}>
              <table className="table">
                <caption className="visually-hidden">Reference passages added to the prompt, in rank order</caption>
                <thead>
                  <tr>
                    <th scope="col">Document</th>
                    <th scope="col">Source ID</th>
                    <th scope="col">Chunk</th>
                    <th scope="col">Similarity</th>
                  </tr>
                </thead>
                <tbody>
                  {rag.sources.map((source) => (
                    <tr key={`${source.sourceId}-${source.chunkIndex}`}>
                      <td>{source.documentName}</td>
                      <td><code>{source.sourceId}</code></td>
                      <td>{source.chunkIndex}</td>
                      <td>{scoreLabel(source.similarityScore)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </>
      )}
    </section>
  )
}
