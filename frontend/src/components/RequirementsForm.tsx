import { useEffect, useRef, useState } from 'react'
import { SCENARIO_CATEGORIES, type ScenarioCategory } from '../api/types'
import {
  LIMITS,
  REQUIREMENT_SAMPLES,
  findSample,
  type FormErrors,
  type RequirementForm,
  type SampleId,
} from '../domain/requirementForm'
import { SUPPORTED_FIELDS } from '../domain/supportedFields'

interface RequirementsFormProps {
  form: RequirementForm
  errors: FormErrors
  busy: boolean
  /**
   * Changes each time the user submits a form that failed validation. The first invalid field then
   * receives focus. Focus never moves on ordinary typing, only in response to that submit.
   */
  errorFocusToken?: number
  onChange: (patch: Partial<RequirementForm>) => void
  onLoadSample: (id: SampleId) => void
  onAnalyze: () => void
}

/** Field keys in the order they appear on the page, with the id of the control that takes focus. */
const FIELD_ORDER: { key: keyof RequirementForm; controlId: string; label: string }[] = [
  { key: 'datasetName', controlId: 'dataset-name', label: 'Dataset name' },
  { key: 'requirements', controlId: 'requirements', label: 'Business requirements' },
  { key: 'recordCount', controlId: 'record-count', label: 'Number of records' },
  { key: 'seed', controlId: 'seed', label: 'Random seed' },
  { key: 'categories', controlId: `category-${SCENARIO_CATEGORIES[0]}`, label: 'Scenario categories' },
]

const CATEGORY_HELP: Record<ScenarioCategory, string> = {
  POSITIVE: 'Records that satisfy every rule.',
  NEGATIVE: 'Records that intentionally break one rule.',
  BOUNDARY: 'Records at the edge of an allowed range.',
}

function describedBy(...ids: (string | false | undefined)[]): string | undefined {
  const present = ids.filter(Boolean)
  return present.length > 0 ? present.join(' ') : undefined
}

export function RequirementsForm({
  form,
  errors,
  busy,
  errorFocusToken = 0,
  onChange,
  onLoadSample,
  onAnalyze,
}: RequirementsFormProps) {
  const formRef = useRef<HTMLFormElement>(null)
  const errorList = FIELD_ORDER.filter(({ key }) => errors[key] !== undefined)
  const [sampleId, setSampleId] = useState<SampleId | ''>('')
  const selectedSample = sampleId === '' ? undefined : findSample(sampleId)

  const chooseSample = (value: string) => {
    const sample = findSample(value)
    if (!sample) return
    setSampleId(sample.id)
    onLoadSample(sample.id)
  }

  // Move focus only when a submit has just failed, never while the user is editing.
  const errorsRef = useRef(errors)
  errorsRef.current = errors
  useEffect(() => {
    if (errorFocusToken === 0) return
    const first = FIELD_ORDER.find(({ key }) => errorsRef.current[key] !== undefined)
    if (first) formRef.current?.querySelector<HTMLElement>(`#${first.controlId}`)?.focus()
  }, [errorFocusToken])

  const toggleCategory = (category: ScenarioCategory) => {
    const next = form.categories.includes(category)
      ? form.categories.filter((c) => c !== category)
      : [...form.categories, category]
    onChange({ categories: next })
  }

  const focusField = (controlId: string) => (event: React.MouseEvent) => {
    event.preventDefault()
    formRef.current?.querySelector<HTMLElement>(`#${controlId}`)?.focus()
  }

  return (
    <form
      ref={formRef}
      id="step-requirements"
      className="card form"
      aria-labelledby="requirements-heading"
      noValidate
      onSubmit={(event) => {
        event.preventDefault()
        onAnalyze()
      }}
    >
      <div className="card__header">
        <div>
          <p className="eyebrow">Step 1</p>
          <h2 id="requirements-heading">Requirements</h2>
        </div>
        <div className="sample-picker">
          <label htmlFor="sample-select" className="sample-picker__label">Start from a testing example</label>
          <select
            id="sample-select"
            className="sample-picker__select"
            value={sampleId}
            onChange={(e) => chooseSample(e.target.value)}
            aria-describedby="sample-hint"
            disabled={busy}
          >
            <option value="">Choose an example</option>
            {REQUIREMENT_SAMPLES.map((sample) => (
              <option key={sample.id} value={sample.id}>{sample.label}</option>
            ))}
          </select>
        </div>
      </div>
      <p id="sample-hint" className="field__hint">
        {selectedSample
          ? `${selectedSample.description} Fills the requirements below; edit them freely. Nothing is analysed until you press Analyze requirements.`
          : 'Fills the requirements below; edit them freely. Nothing is analysed until you press Analyze requirements.'}
      </p>

      <section className="supported" aria-labelledby="supported-heading">
        <h3 id="supported-heading">Supported fields</h3>
        <p id="supported-scope" className="field__hint">
          Version 1 supports customer-registration data only. Rules can refer to these six fields.
        </p>
        <ul className="supported__list" aria-describedby="supported-scope">
          {SUPPORTED_FIELDS.map((field) => (
            <li key={field.name} className="supported__item">
              <code className="supported__name">{field.name}</code>
              <span className="supported__desc">{field.description}</span>
            </li>
          ))}
        </ul>
      </section>

      {errorList.length > 0 && (
        <section className="error-summary" id="form-error-summary" aria-labelledby="error-summary-heading">
          <h3 id="error-summary-heading">
            {errorList.length === 1 ? 'There is 1 problem to fix' : `There are ${errorList.length} problems to fix`}
          </h3>
          <ul className="error-summary__list">
            {errorList.map(({ key, controlId, label }) => (
              <li key={key}>
                <a href={`#${controlId}`} onClick={focusField(controlId)}>
                  {label}: {errors[key]}
                </a>
              </li>
            ))}
          </ul>
        </section>
      )}

      <div className="field">
        <label htmlFor="dataset-name">Dataset name</label>
        <p id="dataset-name-hint" className="field__hint">
          A short name for this dataset. It is used in downloaded file names. Up to {LIMITS.datasetNameMax} characters.
        </p>
        <input
          id="dataset-name"
          type="text"
          value={form.datasetName}
          onChange={(e) => onChange({ datasetName: e.target.value })}
          aria-invalid={errors.datasetName ? true : undefined}
          aria-describedby={describedBy('dataset-name-hint', errors.datasetName && 'dataset-name-error')}
          aria-required="true"
          disabled={busy}
        />
        {errors.datasetName && (
          <p id="dataset-name-error" className="field__error">{errors.datasetName}</p>
        )}
      </div>

      <div className="field">
        <label htmlFor="requirements">Business requirements</label>
        <p id="requirements-hint" className="field__hint">
          Describe the rules in plain language. Up to {LIMITS.requirementsMax} characters.
        </p>
        <textarea
          id="requirements"
          rows={5}
          value={form.requirements}
          onChange={(e) => onChange({ requirements: e.target.value })}
          aria-invalid={errors.requirements ? true : undefined}
          aria-describedby={describedBy('requirements-hint', errors.requirements && 'requirements-error')}
          aria-required="true"
          disabled={busy}
        />
        {errors.requirements && (
          <p id="requirements-error" className="field__error">{errors.requirements}</p>
        )}
      </div>

      <div className="form__row">
        <div className="field">
          <label htmlFor="record-count">Number of records</label>
          <p id="record-count-hint" className="field__hint">
            Whole number from {LIMITS.recordCountMin} to {LIMITS.recordCountMax}.
          </p>
          <input
            id="record-count"
            type="text"
            inputMode="numeric"
            value={form.recordCount}
            onChange={(e) => onChange({ recordCount: e.target.value })}
            aria-invalid={errors.recordCount ? true : undefined}
            aria-describedby={describedBy('record-count-hint', errors.recordCount && 'record-count-error')}
            aria-required="true"
            disabled={busy}
          />
          {errors.recordCount && (
            <p id="record-count-error" className="field__error">{errors.recordCount}</p>
          )}
        </div>

        <div className="field">
          <label htmlFor="seed">Random seed (optional)</label>
          <p id="seed-hint" className="field__hint">
            Leave empty to choose a new seed. The seed used is shown with the results.
          </p>
          <input
            id="seed"
            type="text"
            inputMode="numeric"
            value={form.seed}
            onChange={(e) => onChange({ seed: e.target.value })}
            aria-invalid={errors.seed ? true : undefined}
            aria-describedby={describedBy('seed-hint', errors.seed && 'seed-error')}
            disabled={busy}
          />
          {errors.seed && <p id="seed-error" className="field__error">{errors.seed}</p>}
        </div>
      </div>

      <fieldset
        className="field"
        aria-describedby={describedBy('categories-hint', errors.categories && 'categories-error')}
      >
        <legend>Scenario categories</legend>
        <p id="categories-hint" className="field__hint">Choose at least one kind of record to generate.</p>
        <div className="checkbox-group">
          {SCENARIO_CATEGORIES.map((category) => (
            <div key={category} className="checkbox-item">
              <label className="checkbox">
                <input
                  id={`category-${category}`}
                  type="checkbox"
                  checked={form.categories.includes(category)}
                  onChange={() => toggleCategory(category)}
                  aria-describedby={`category-${category}-help`}
                  disabled={busy}
                />
                {category}
              </label>
              <p id={`category-${category}-help`} className="checkbox__help">{CATEGORY_HELP[category]}</p>
            </div>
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
