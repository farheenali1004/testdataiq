import { SCENARIO_CATEGORIES, type ScenarioCategory, type ScenarioSummary } from '../api/types'
import { LIMITS, parseRecordCount } from '../domain/requirementForm'
import { suggestRecordCount } from '../domain/scenarioCoverage'

interface ScenarioPlanProps {
  summary: ScenarioSummary
  categories: ScenarioCategory[]
  recordCount: string
  disabled: boolean
  onUseRecords: (count: number) => void
}

/**
 * What the backend planned, and how many records one pass through it needs. The suggestion is a floor
 * of one record per scenario. It is not a promise: actual coverage is reported with the generated results.
 */
export function ScenarioPlan({ summary, categories, recordCount, disabled, onUseRecords }: ScenarioPlanProps) {
  const suggestion = suggestRecordCount(summary, categories, parseRecordCount(recordCount), SCENARIO_CATEGORIES)
  const breakdown = Object.entries(summary.byCategory)
    .map(([category, count]) => `${category.toLowerCase()} ${count}`)
    .join(', ')

  return (
    <div className="scenario-plan" aria-labelledby="scenario-plan-heading" role="group">
      <h3 id="scenario-plan-heading">Scenario coverage plan</h3>
      <p>
        {summary.totalScenarios} feasible {summary.totalScenarios === 1 ? 'scenario' : 'scenarios'}
        {breakdown ? `: ${breakdown}` : ''}.
      </p>

      {suggestion && !suggestion.satisfied && suggestion.withinLimit && (
        <div className="suggestion">
          <p>
            {suggestion.recommended} records are needed to represent all {suggestion.feasible} feasible scenarios
            {suggestion.allCategories ? '' : ' in the selected categories'} at least once.
          </p>
          <button
            type="button"
            className="button button--secondary"
            onClick={() => onUseRecords(suggestion.recommended)}
            disabled={disabled}
          >
            Use {suggestion.recommended} records
          </button>
        </div>
      )}
      {suggestion && !suggestion.satisfied && !suggestion.withinLimit && (
        <p className="notice notice--warning">
          Representing all {suggestion.feasible} feasible scenarios needs {suggestion.recommended} records, which is
          more than the limit of {LIMITS.recordCountMax}. Some scenarios will not be covered.
        </p>
      )}
      {suggestion && suggestion.satisfied && (
        <div className="suggestion">
          <p>
            A record count of {recordCount.trim()} is enough to represent all {suggestion.feasible} feasible scenarios
            {suggestion.allCategories ? '' : ' in the selected categories'} at least once.
          </p>
          {Number(recordCount.trim()) === suggestion.recommended && (
            // Stays focusable after it is pressed, so keyboard focus is not lost when the count is applied.
            <button type="button" className="button button--secondary" aria-disabled="true">
              Using {suggestion.recommended} records
            </button>
          )}
        </div>
      )}
      <p className="muted">Actual coverage is reported with the generated results.</p>

      {summary.infeasible.length > 0 && (
        <>
          <p className="muted">Scenarios the planner cannot produce for these rules, so they will never be covered:</p>
          <ul className="list">
            {summary.infeasible.map((item) => (
              <li key={item.scenarioId}>{item.name}: {item.reason}</li>
            ))}
          </ul>
        </>
      )}
    </div>
  )
}
