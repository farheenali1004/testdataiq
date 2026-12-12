import type { GenerateResponse } from '../api/types'
import { ExportPanel } from './ExportPanel'

interface ResultsViewProps {
  result: GenerateResponse
}

function MatchBadge({ status }: { status: 'MATCH' | 'MISMATCH' }) {
  // The text carries the meaning; colour is only reinforcement.
  return <span className={`badge badge--${status === 'MATCH' ? 'match' : 'mismatch'}`}>{status}</span>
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

  return (
    <section className="card" aria-labelledby="results-heading">
      <h2 id="results-heading">5. Generated data</h2>
      <p className="muted">
        Dataset <strong>{result.datasetName}</strong> · {result.recordCount} records · seed{' '}
        <code>{result.seed}</code> · categories {result.categories.join(', ')}
      </p>

      <ExportPanel result={result} />

      <dl className="stats">
        <Stat label="Records" value={summary.totalRecords} />
        <Stat label="Valid" value={summary.validRecords} />
        <Stat label="Invalid" value={summary.invalidRecords} />
        <Stat label="MATCH" value={summary.matchedRecords} />
        <Stat label="MISMATCH" value={summary.mismatchedRecords} />
        <Stat label="Scenarios covered" value={`${coverage.coveredScenarios} of ${coverage.feasibleScenarios}`} />
      </dl>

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

      <h3>Validation mismatches</h3>
      {mismatches.length === 0 ? (
        <p className="muted">No mismatches: every record's actual validation matches its scenario.</p>
      ) : (
        <div className="table-wrap">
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
                  <td>{m.reason}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <h3>Violations by rule</h3>
      <ul className="chips" aria-label="Violation counts by rule">
        {ruleIds.map((id) => (
          <li key={id} className="chip">
            {id}: {summary.violationsByRuleId[id]}
          </li>
        ))}
      </ul>

      <h3>Records</h3>
      <div className="table-wrap" tabIndex={0} aria-label="Generated records, scroll horizontally on small screens">
        <table className="table table--records">
          <caption className="visually-hidden">Generated customer records with scenario and validation results</caption>
          <thead>
            <tr>
              <th scope="col">Row</th>
              <th scope="col">Scenario</th>
              <th scope="col">Category</th>
              <th scope="col">Expected</th>
              <th scope="col">Actual</th>
              <th scope="col">Match</th>
              <th scope="col">Violated rules</th>
              <th scope="col">Customer ID</th>
              <th scope="col">Name</th>
              <th scope="col">Age</th>
              <th scope="col">Email</th>
              <th scope="col">Mobile</th>
              <th scope="col">Balance</th>
            </tr>
          </thead>
          <tbody>
            {records.map((r) => (
              <tr key={r.index}>
                <td>{r.index + 1}</td>
                <td>{r.scenarioId}</td>
                <td>{r.category}</td>
                <td>{r.expectedResult}</td>
                <td>{r.actualValid ? 'VALID' : 'INVALID'}</td>
                <td><MatchBadge status={r.scenarioMatch} /></td>
                <td>{r.violatedRuleIds.length > 0 ? r.violatedRuleIds.join(', ') : 'None'}</td>
                <td>{r.customerId ?? '—'}</td>
                <td>{r.customerName ?? '—'}</td>
                <td>{r.age ?? '—'}</td>
                <td>{r.email ?? '—'}</td>
                <td>{r.mobileNumber ?? '—'}</td>
                <td>{r.accountBalance ?? '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  )
}
