import { useEffect, useRef, useState } from 'react'
import { ApiError, analyzeRequirements, generateData } from './api/client'
import type { AnalysisResponse, GenerateResponse } from './api/types'
import { AnalysisDetails, countNotes } from './components/AnalysisDetails'
import { AnalysisPanel } from './components/AnalysisPanel'
import { ErrorNotice } from './components/ErrorNotice'
import { PlanReview } from './components/PlanReview'
import { RequirementsForm } from './components/RequirementsForm'
import { ResultsView } from './components/ResultsView'
import { ScenarioPlan } from './components/ScenarioPlan'
import { StepIndicator } from './components/StepIndicator'
import {
  isAnalysisStale,
  isPlanApproved,
  planFromAnalysis,
  type AnalysedInput,
  type ApprovedPlan,
} from './domain/approval'
import {
  EMPTY_FORM,
  findSample,
  hasErrors,
  randomSeed,
  sampleFormPatch,
  seedFromText,
  toGenerateRequest,
  validateForm,
  validateGenerationInput,
  type FormErrors,
  type RequirementForm,
  type SampleId,
} from './domain/requirementForm'

type AnalysisState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'success'; id: number; analysed: AnalysedInput; result: AnalysisResponse }
  | { status: 'error'; error: ApiError }

type GenerationState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'success'; result: GenerateResponse }
  | { status: 'error'; error: ApiError }

function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error
  return new ApiError('UNEXPECTED_ERROR', 'Something went wrong. Try again.', 0)
}

export const PAGE_TITLE = 'TestDataIQ | AI-Powered Synthetic Test Data'

/** A request to move keyboard focus to the first usable element in `ids`, made after a step completes. */
interface FocusRequest {
  ids: string[]
  seq: number
}

/** True while the user is typing in an editable text control; focus and scroll must not be taken from them. */
function isTyping(): boolean {
  const active = document.activeElement
  if (!(active instanceof HTMLInputElement || active instanceof HTMLTextAreaElement)) return false
  if (active.disabled || active.readOnly) return false
  return active instanceof HTMLTextAreaElement || !['checkbox', 'radio', 'button', 'submit'].includes(active.type)
}

/** Form fields that the generated results depend on. */
const RESULT_INPUTS = ['datasetName', 'recordCount', 'categories', 'seed'] as const satisfies readonly (keyof RequirementForm)[]

export default function App() {
  const [form, setForm] = useState<RequirementForm>(EMPTY_FORM)
  const [formErrors, setFormErrors] = useState<FormErrors>({})
  const [analysis, setAnalysis] = useState<AnalysisState>({ status: 'idle' })
  const [approval, setApproval] = useState<ApprovedPlan | null>(null)
  const [approvalReset, setApprovalReset] = useState(false)
  const [generation, setGeneration] = useState<GenerationState>({ status: 'idle' })
  const [announcement, setAnnouncement] = useState({ text: '', seq: 0 })
  const [focusRequest, setFocusRequest] = useState<FocusRequest | null>(null)
  const [errorFocusToken, setErrorFocusToken] = useState(0)
  const nextAnalysisId = useRef(1)
  const analysisController = useRef<AbortController | null>(null)
  const generationController = useRef<AbortController | null>(null)

  useEffect(() => {
    document.title = PAGE_TITLE
  }, [])

  // Moves focus (and the viewport) to the section a step just produced. Skipped while the user is typing.
  useEffect(() => {
    if (focusRequest === null || isTyping()) return
    for (const id of focusRequest.ids) {
      const element = document.getElementById(id)
      if (!element || (element instanceof HTMLButtonElement && element.disabled)) continue
      element.focus({ preventScroll: true })
      const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false
      element.scrollIntoView?.({ behavior: reduceMotion ? 'auto' : 'smooth', block: 'start' })
      return
    }
  }, [focusRequest])

  const announce = (text: string) => setAnnouncement((current) => ({ text, seq: current.seq + 1 }))
  const moveFocusTo = (...ids: string[]) => setFocusRequest((current) => ({ ids, seq: (current?.seq ?? 0) + 1 }))

  // Cancel in-flight requests when the page goes away.
  useEffect(() => {
    return () => {
      analysisController.current?.abort()
      generationController.current?.abort()
    }
  }, [])

  const analysisBusy = analysis.status === 'loading'
  const generationBusy = generation.status === 'loading'
  const busy = analysisBusy || generationBusy

  const analysedInput = analysis.status === 'success' ? analysis.analysed : null
  const analysisId = analysis.status === 'success' ? analysis.id : null
  const stale = analysedInput !== null && isAnalysisStale(form.requirements, analysedInput)
  const approved = isPlanApproved(approval, analysisId, analysedInput, form.requirements)

  /** Any change to the requirements invalidates the approval and the results built from it. */
  const updateForm = (patch: Partial<RequirementForm>) => {
    const requirementsChanged =
      patch.requirements !== undefined && patch.requirements.trim() !== form.requirements.trim()
    // Results (and their exports) describe one generation run. Any input of that run that changes makes them stale.
    const resultInputChanged = RESULT_INPUTS.some(
      (key) => patch[key] !== undefined && JSON.stringify(patch[key]) !== JSON.stringify(form[key]),
    )
    setForm({ ...form, ...patch })
    if (requirementsChanged) {
      if (approval !== null) setApprovalReset(true)
      setApproval(null)
    }
    if (requirementsChanged || resultInputChanged) {
      setGeneration({ status: 'idle' })
    }
    setFormErrors((current) => {
      const cleared = { ...current }
      for (const key of Object.keys(patch) as (keyof RequirementForm)[]) delete cleared[key]
      return cleared
    })
  }

  // Loading a sample only fills the requirements (and a suggested name). It goes through updateForm, so an
  // approval for the previous text is withdrawn exactly as it is when the user types. It never runs analysis.
  const loadSample = (id: SampleId) => {
    const sample = findSample(id)
    if (sample) updateForm(sampleFormPatch(form, sample))
  }

  const reportFormErrors = (errors: FormErrors) => {
    const count = Object.values(errors).filter((message) => message !== undefined).length
    announce(`The form has ${count} ${count === 1 ? 'problem' : 'problems'}. Focus moved to the first one.`)
    setErrorFocusToken((token) => token + 1)
  }

  const analyze = () => {
    const errors = validateForm(form)
    setFormErrors(errors)
    if (hasErrors(errors)) {
      reportFormErrors(errors)
      return
    }

    analysisController.current?.abort()
    const controller = new AbortController()
    analysisController.current = controller
    const requirements = form.requirements.trim()
    const id = nextAnalysisId.current++

    setAnalysis({ status: 'loading' })
    setApproval(null)
    setApprovalReset(false)
    setGeneration({ status: 'idle' })

    analyzeRequirements({ requirements }, controller.signal)
      .then((result) => {
        if (controller.signal.aborted) return
        setAnalysis({ status: 'success', id, analysed: { requirements }, result })
        const count = result.rules.length
        announce(`Analysis complete. ${count} ${count === 1 ? 'rule' : 'rules'} extracted. Review and approve the plan.`)
        moveFocusTo('analysis-heading')
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        setAnalysis({ status: 'error', error: toApiError(error) })
        moveFocusTo('analysis-error-heading')
      })
  }

  const approve = () => {
    if (analysis.status !== 'success' || stale) return
    setApproval({ analysisId: analysis.id, rules: planFromAnalysis(analysis.result.rules) })
    setApprovalReset(false)
    announce('Plan approved. Generate data is now available.')
    moveFocusTo('generate-button', 'generate-heading')
  }

  const useRecordCount = (count: number) => {
    updateForm({ recordCount: String(count) })
    announce(`Record count set to ${count}.`)
  }

  const generate = () => {
    if (!approval || !approved) return
    const errors = validateForm(form)
    setFormErrors(errors)
    if (hasErrors(errors)) {
      reportFormErrors(errors)
      return
    }

    // A blank seed means a new one; the seed actually used is returned and shown with the results.
    const seed = seedFromText(form.seed) ?? randomSeed()
    const request = toGenerateRequest(form, approval.rules, seed)

    generationController.current?.abort()
    const controller = new AbortController()
    generationController.current = controller
    setGeneration({ status: 'loading' })

    generateData(request, controller.signal)
      .then((result) => {
        if (controller.signal.aborted) return
        setGeneration({ status: 'success', result })
        const { coveredScenarios, feasibleScenarios } = result.coverage
        announce(
          `Generation complete. ${result.summary.totalRecords} records generated. ` +
            `Scenario coverage ${coveredScenarios} of ${feasibleScenarios}. ` +
            `${result.summary.mismatchedRecords} unexpected results. Results are shown below.`,
        )
        moveFocusTo('results-heading')
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        setGeneration({ status: 'error', error: toApiError(error) })
        moveFocusTo('generation-error')
      })
  }

  const generationBlocked = !approved || busy || hasErrors(validateGenerationInput(form))

  const analysisReady = analysis.status === 'success' && !stale

  return (
    <div className="app">
      <a className="skip-link" href="#main-content">Skip to main content</a>
      <header className="app__header">
        <div className="container">
          <h1>TestDataIQ</h1>
          <p>Describe customer rules in plain language, approve the AI-proposed plan, and generate validated test data.</p>
        </div>
      </header>

      <div className="app__steps">
        <div className="container">
          <StepIndicator
            facts={{
              analysisLoading: analysisBusy,
              analysisReady,
              approved,
              generated: generation.status === 'success',
            }}
          />
        </div>
      </div>

      <div className="visually-hidden" role="status" aria-live="polite" aria-atomic="true">
        <span key={announcement.seq}>{announcement.text}</span>
      </div>

      <main id="main-content" className="container app__main" aria-busy={busy} tabIndex={-1}>
        <RequirementsForm
          form={form}
          errors={formErrors}
          busy={busy}
          errorFocusToken={errorFocusToken}
          onChange={updateForm}
          onLoadSample={loadSample}
          onAnalyze={analyze}
        />

        {analysis.status === 'loading' && (
          <section id="step-analysis" className="card" aria-labelledby="analysis-loading-heading">
            <p className="eyebrow">Step 2</p>
            <h2 id="analysis-loading-heading">AI analysis</h2>
            <p role="status" className="status">
              <span className="spinner" aria-hidden="true" /> Analyzing requirements. This can take a few seconds.
            </p>
          </section>
        )}

        {analysis.status === 'error' && (
          <section id="step-analysis" className="card" aria-labelledby="analysis-error-heading">
            <p className="eyebrow">Step 2</p>
            <h2 id="analysis-error-heading" tabIndex={-1}>AI analysis</h2>
            <ErrorNotice error={analysis.error} onRetry={analyze} retryLabel="Retry analysis" />
          </section>
        )}

        {analysis.status === 'success' && (
          <>
            <AnalysisPanel result={analysis.result} stale={stale} />
            <PlanReview
              rules={analysis.result.rules}
              approved={approved}
              stale={stale}
              busy={busy}
              approvalWasReset={approvalReset}
              noteCount={countNotes(analysis.result)}
              onApprove={approve}
              onAnalyzeAgain={analyze}
            />
            <AnalysisDetails result={analysis.result} />
          </>
        )}

        {analysis.status === 'success' && (
          <section id="step-generate" className="card" aria-labelledby="generate-heading">
            <p className="eyebrow">Step 4</p>
            <h2 id="generate-heading" tabIndex={-1}>Generate data</h2>
            <p>
              Generates {form.recordCount || '…'} records in categories {form.categories.join(', ') || 'none selected'}.
              This step does not call the AI model or MCP tools.
            </p>
            <ScenarioPlan
              summary={analysis.result.scenarioSummary}
              categories={form.categories}
              recordCount={form.recordCount}
              disabled={busy}
              onUseRecords={useRecordCount}
            />
            {!approved && (
              <p className="muted">Generation is disabled until the plan is approved.</p>
            )}
            <div className="form__actions">
              <button
                id="generate-button"
                type="button"
                className="button button--primary"
                onClick={generate}
                disabled={generationBlocked}
              >
                {generationBusy ? 'Generating…' : 'Generate data'}
              </button>
            </div>
            {generation.status === 'loading' && (
              <p role="status" className="status">
                <span className="spinner" aria-hidden="true" /> Generating records.
              </p>
            )}
            {generation.status === 'error' && (
              <div id="generation-error" tabIndex={-1}>
                <ErrorNotice error={generation.error} onRetry={generate} retryLabel="Retry generation" />
              </div>
            )}
          </section>
        )}

        {generation.status === 'success' && <ResultsView result={generation.result} />}
      </main>
    </div>
  )
}
