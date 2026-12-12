import { SCENARIO_CATEGORIES, type ScenarioCategory } from '../api/types'
import { LIMITS, type FormErrors, type RequirementForm } from '../domain/requirementForm'

interface RequirementsFormProps {
  form: RequirementForm
  errors: FormErrors
  busy: boolean
  onChange: (patch: Partial<RequirementForm>) => void
  onLoadSample: () => void
  onAnalyze: () => void
}

export function RequirementsForm({ form, errors, busy, onChange, onLoadSample, onAnalyze }: RequirementsFormProps) {
  const toggleCategory = (category: ScenarioCategory) => {
    const next = form.categories.includes(category)
      ? form.categories.filter((c) => c !== category)
      : [...form.categories, category]
    onChange({ categories: next })
  }

  return (
    <form
      className="card form"
      aria-labelledby="requirements-heading"
      noValidate
      onSubmit={(event) => {
        event.preventDefault()
        onAnalyze()
      }}
    >
      <div className="card__header">
        <h2 id="requirements-heading">1. Requirements</h2>
        <button type="button" className="button button--secondary" onClick={onLoadSample} disabled={busy}>
          Load customer registration example
        </button>
      </div>

      <div className="field">
        <label htmlFor="dataset-name">Dataset name</label>
        <input
          id="dataset-name"
          type="text"
          value={form.datasetName}
          onChange={(e) => onChange({ datasetName: e.target.value })}
          aria-invalid={errors.datasetName ? true : undefined}
          aria-describedby={errors.datasetName ? 'dataset-name-error' : undefined}
          disabled={busy}
        />
        {errors.datasetName && (
          <p id="dataset-name-error" className="field__error">{errors.datasetName}</p>
        )}
      </div>

      <div className="field">
        <label htmlFor="requirements">Business requirements</label>
        <p className="field__hint">Describe the rules in plain language. Up to {LIMITS.requirementsMax} characters.</p>
        <textarea
          id="requirements"
          rows={5}
          value={form.requirements}
          onChange={(e) => onChange({ requirements: e.target.value })}
          aria-invalid={errors.requirements ? true : undefined}
          aria-describedby={errors.requirements ? 'requirements-error' : 'requirements-hint'}
          disabled={busy}
        />
        {errors.requirements && (
          <p id="requirements-error" className="field__error">{errors.requirements}</p>
        )}
      </div>

      <div className="form__row">
        <div className="field">
          <label htmlFor="record-count">Number of records</label>
          <p className="field__hint">Whole number from {LIMITS.recordCountMin} to {LIMITS.recordCountMax}.</p>
          <input
            id="record-count"
            type="text"
            inputMode="numeric"
            value={form.recordCount}
            onChange={(e) => onChange({ recordCount: e.target.value })}
            aria-invalid={errors.recordCount ? true : undefined}
            aria-describedby={errors.recordCount ? 'record-count-error' : undefined}
            disabled={busy}
          />
          {errors.recordCount && (
            <p id="record-count-error" className="field__error">{errors.recordCount}</p>
          )}
        </div>

        <div className="field">
          <label htmlFor="seed">Random seed (optional)</label>
          <p className="field__hint">Leave empty to choose a new seed. The seed used is shown with the results.</p>
          <input
            id="seed"
            type="text"
            inputMode="numeric"
            value={form.seed}
            onChange={(e) => onChange({ seed: e.target.value })}
            aria-invalid={errors.seed ? true : undefined}
            aria-describedby={errors.seed ? 'seed-error' : undefined}
            disabled={busy}
          />
          {errors.seed && <p id="seed-error" className="field__error">{errors.seed}</p>}
        </div>
      </div>

      <fieldset className="field" aria-describedby={errors.categories ? 'categories-error' : undefined}>
        <legend>Scenario categories</legend>
        <div className="checkbox-group">
          {SCENARIO_CATEGORIES.map((category) => (
            <label key={category} className="checkbox">
              <input
                type="checkbox"
                checked={form.categories.includes(category)}
                onChange={() => toggleCategory(category)}
                disabled={busy}
              />
              {category}
            </label>
          ))}
        </div>
        {errors.categories && <p id="categories-error" className="field__error">{errors.categories}</p>}
      </fieldset>

      <div className="form__actions">
        <button type="submit" className="button button--primary" disabled={busy}>
          {busy ? 'Analyzing…' : 'Analyze requirements'}
        </button>
      </div>
    </form>
  )
}
