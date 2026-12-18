import type { GenerateResponse } from '../api/types'
import { ExportPanel } from './ExportPanel'

interface ResultsViewProps {
  result: GenerateResponse
}

/** Backend scenarioMatch values shown in plain words. The text carries the meaning; colour only reinforces it. */
const STATUS_LABEL = { MATCH: 'As Expected', MISMATCH: 'Unexpected Result' } as const

function StatusBadge({ status }: { status: 'MATCH' | 'MISMATCH' }) {
  return (
    <span className={`badge badge--${status === 'MATCH' ? 'match' : 'mismatch'}`}>{STATUS_LABEL[status]}</span>
  )
}

function Stat({ label, value }: { label: string; value: string | number }) {
  return (
    <div className="stat">
      <dt>{label}</dt>
      <dd>{value}</dd>
    </div>
  )
}

export function ResultsView({ result }: ResultsViewProps) {
  const { summary, coverage, mismatches, records } = result
  const ruleIds = Object.keys(summary.violationsByRuleId)
  const byCategory = (category: string) => summary.recordsByCategory[category] ?? 0

  return (
    <section id="step-results" className="card" aria-labelledby="results-heading">
      <p className="eyebrow">Step 5</p>
      <h2 id="results-heading" tabIndex={-1}>Generated data</h2>
      <p className="muted">
        Dataset <strong>{result.datasetName}</strong> · {result.recordCount} records · seed{' '}
        <code>{result.seed}</code> · categories {result.categories.join(', ')}
      </p>

      <dl className="stats">
        <Stat label="Total generated records" value={summary.totalRecords} />
        <Stat label="Positive records" value={byCategory('POSITIVE')} />
        <Stat label="Negative records" value={byCategory('NEGATIVE')} />
        <Stat label="Boundary records" value={byCategory('BOUNDARY')} />
        <Stat label="Scenario coverage" value={`${coverage.coveredScenarios} of ${coverage.feasibleScenarios}`} />
        <Stat label="Unexpected results" value={summary.mismatchedRecords} />
      </dl>
      <p className="muted">Negative records intentionally violate business rules to support testing.</p>

      <ExportPanel result={result} />

      <h3 id="records-heading">Records</h3>
      <div
        className="table-wrap"
        role="region"
        tabIndex={0}
        aria-labelledby="records-heading"
        aria-describedby="records-scroll-hint"
      >
        <table className="table table--records">
          <caption className="visually-hidden">Generated customer records with scenario and validation results</caption>
          <thead>
            <tr>
              <th scope="col">Customer ID</th>
              <th scope="col">Customer Name</th>
              <th scope="col">Age</th>
              <th scope="col">Email</th>
              <th scope="col">Mobile</th>
              <th scope="col">Balance</th>
              <th scope="col">Scenario</th>
              <th scope="col">Category</th>
              <th scope="col">Expected</th>
              <th scope="col">Actual</th>
              <th scope="col">Violations</th>
              <th scope="col">Status</th>
            </tr>
          </thead>
          <tbody>
            {records.map((r) => (
              <tr key={r.index}>
                <td>{r.customerId ?? '—'}</td>
                <td>{r.customerName ?? '—'}</td>
                <td>{r.age ?? '—'}</td>
                <td>{r.email ?? '—'}</td>
                <td>{r.mobileNumber ?? '—'}</td>
                <td>{r.accountBalance ?? '—'}</td>
                <td>{r.scenarioId}</td>
                <td>{r.category}</td>
                <td>{r.expectedResult}</td>
                <td>{r.actualValid ? 'VALID' : 'INVALID'}</td>
                <td>{r.violatedRuleIds.length > 0 ? r.violatedRuleIds.join(', ') : 'None'}</td>
                <td><StatusBadge status={r.scenarioMatch} /></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p id="records-scroll-hint" className="field__hint">
        The table scrolls sideways on narrow screens. Focus it and use the arrow keys to scroll.
      </p>

      <h3>Scenario coverage</h3>
      {coverage.complete ? (
        <p className="notice notice--success" role="status">
          All {coverage.feasibleScenarios} feasible scenarios are covered.
        </p>
      ) : (
        <div className="notice notice--warning" role="status">
          <p>
            Coverage is incomplete: {coverage.coveredScenarios} of {coverage.feasibleScenarios} feasible scenarios
            are covered. The scenarios below were not generated. Increase the record count to cover more of them.
          </p>
          <ul className="list">
            {coverage.uncovered.map((item) => (
              <li key={item.scenarioId}>
                <strong>{item.scenarioId}</strong> {item.name}: {item.reason}
              </li>
            ))}
          </ul>
        </div>
      )}

      <h3 id="unexpected-heading">Unexpected results</h3>
      {mismatches.length === 0 ? (
        <p className="muted">No unexpected results: every record's actual validation matches its scenario.</p>
      ) : (
        <div className="table-wrap" role="region" tabIndex={0} aria-labelledby="unexpected-heading">
          <table className="table">
            <caption className="visually-hidden">Records whose validation differs from the scenario</caption>
            <thead>
              <tr>
                <th scope="col">Row</th>
                <th scope="col">Scenario</th>
                <th scope="col">Expected</th>
                <th scope="col">Violated rules</th>
                <th scope="col">Reason</th>
              </tr>
            </thead>
            <tbody>
              {mismatches.map((m) => (
                <tr key={`${m.index}-${m.scenarioId}`}>
                  <td>{m.index + 1}</td>
                  <td>{m.scenarioId}</td>
                  <td>{m.expectedResult}</td>
                  <td>{m.violatedRuleIds.join(', ') || 'None'}</td>
                  <td className="table__wrap">{m.reason}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <h3>Violations by rule</h3>
      {ruleIds.length === 0 ? (
        <p className="muted">No rule violations in these records.</p>
      ) : (
        <ul className="chips" aria-label="Violation counts by rule">
          {ruleIds.map((id) => (
            <li key={id} className="chip">
              {id}: {summary.violationsByRuleId[id]}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
