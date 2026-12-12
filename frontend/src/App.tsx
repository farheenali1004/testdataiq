import { useEffect, useRef, useState } from 'react'
import { ApiError, analyzeRequirements, generateData } from './api/client'
import type { AnalysisResponse, GenerateResponse } from './api/types'
import { AnalysisPanel } from './components/AnalysisPanel'
import { ErrorNotice } from './components/ErrorNotice'
import { PlanReview } from './components/PlanReview'
import { RequirementsForm } from './components/RequirementsForm'
import { ResultsView } from './components/ResultsView'
import {
  isAnalysisStale,
  isPlanApproved,
  planFromAnalysis,
  type AnalysedInput,
  type ApprovedPlan,
} from './domain/approval'
import {
  EMPTY_FORM,
  SAMPLE_FORM,
  hasErrors,
  randomSeed,
  seedFromText,
  toGenerateRequest,
  validateForm,
  validateGenerationInput,
  type FormErrors,
  type RequirementForm,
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

/** Form fields that the generated results depend on. */
const RESULT_INPUTS = ['datasetName', 'recordCount', 'categories', 'seed'] as const satisfies readonly (keyof RequirementForm)[]

export default function App() {
  const [form, setForm] = useState<RequirementForm>(EMPTY_FORM)
  const [formErrors, setFormErrors] = useState<FormErrors>({})
  const [analysis, setAnalysis] = useState<AnalysisState>({ status: 'idle' })
  const [approval, setApproval] = useState<ApprovedPlan | null>(null)
  const [approvalReset, setApprovalReset] = useState(false)
  const [generation, setGeneration] = useState<GenerationState>({ status: 'idle' })
  const nextAnalysisId = useRef(1)
  const analysisController = useRef<AbortController | null>(null)
  const generationController = useRef<AbortController | null>(null)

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

  const loadSample = () => {
    setForm(SAMPLE_FORM)
    setFormErrors({})
    setApproval(null)
    setApprovalReset(false)
    setGeneration({ status: 'idle' })
  }

  const analyze = () => {
    const errors = validateForm(form)
    setFormErrors(errors)
    if (hasErrors(errors)) return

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
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        setAnalysis({ status: 'error', error: toApiError(error) })
      })
  }

  const approve = () => {
    if (analysis.status !== 'success' || stale) return
    setApproval({ analysisId: analysis.id, rules: planFromAnalysis(analysis.result.rules) })
    setApprovalReset(false)
  }

  const generate = () => {
    if (!approval || !approved) return
    const errors = validateForm(form)
    setFormErrors(errors)
    if (hasErrors(errors)) return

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
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        setGeneration({ status: 'error', error: toApiError(error) })
      })
  }

  const generationBlocked = !approved || busy || hasErrors(validateGenerationInput(form))

  return (
    <div className="app">
      <header className="app__header">
        <div className="container">
          <h1>TestDataIQ</h1>
          <p>Describe customer rules in plain language, approve the AI-proposed plan, and generate validated test data.</p>
        </div>
      </header>

      <main className="container app__main" aria-busy={busy}>
        <RequirementsForm
          form={form}
          errors={formErrors}
          busy={busy}
          onChange={updateForm}
          onLoadSample={loadSample}
          onAnalyze={analyze}
        />

        {analysis.status === 'loading' && (
          <section className="card" aria-labelledby="analysis-loading-heading">
            <h2 id="analysis-loading-heading">2. AI analysis</h2>
            <p role="status" className="status">
              <span className="spinner" aria-hidden="true" /> Analyzing requirements. This can take a few seconds.
            </p>
          </section>
        )}

        {analysis.status === 'error' && (
          <section className="card" aria-labelledby="analysis-error-heading">
            <h2 id="analysis-error-heading">2. AI analysis</h2>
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
              onApprove={approve}
              onAnalyzeAgain={analyze}
            />
          </>
        )}

        {analysis.status === 'success' && (
          <section className="card" aria-labelledby="generate-heading">
            <h2 id="generate-heading">4. Generate data</h2>
            <p>
              Generates {form.recordCount || '…'} records in categories {form.categories.join(', ') || 'none selected'}.
              This step does not call the AI model or MCP tools.
            </p>
            {!approved && (
              <p className="muted">Generation is disabled until the plan is approved.</p>
            )}
            <div className="form__actions">
              <button type="button" className="button button--primary" onClick={generate} disabled={generationBlocked}>
                {generationBusy ? 'Generating…' : 'Generate data'}
              </button>
            </div>
            {generation.status === 'loading' && (
              <p role="status" className="status">
                <span className="spinner" aria-hidden="true" /> Generating records.
              </p>
            )}
            {generation.status === 'error' && (
              <ErrorNotice error={generation.error} onRetry={generate} retryLabel="Retry generation" />
            )}
          </section>
        )}

        {generation.status === 'success' && <ResultsView result={generation.result} />}
      </main>
    </div>
  )
}
