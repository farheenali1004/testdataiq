import { useState } from 'react'
import type { GenerateResponse } from '../api/types'
import { downloadText } from '../domain/download'
import { CSV_BOM, MIME_CSV, MIME_JSON, buildCsv, buildJson, safeFilename } from '../domain/export'

interface ExportPanelProps {
  /** The result currently on screen, or null when there is nothing to export. */
  result: GenerateResponse | null
}

/** Download buttons. Both work from the in-memory generation response; they make no API calls. */
export function ExportPanel({ result }: ExportPanelProps) {
  const [message, setMessage] = useState<string | null>(null)
  const disabled = result === null

  const download = (kind: 'csv' | 'json') => {
    if (!result) return
    try {
      if (kind === 'csv') {
        downloadText(CSV_BOM + buildCsv(result), safeFilename(result.datasetName, result.seed, 'csv'), MIME_CSV)
      } else {
        downloadText(buildJson(result), safeFilename(result.datasetName, result.seed, 'json'), MIME_JSON)
      }
      setMessage(`Downloaded ${kind.toUpperCase()} with ${result.records.length} records.`)
    } catch {
      setMessage(`The ${kind.toUpperCase()} download failed. Try again.`)
    }
  }

  return (
    <div className="export">
      <div className="form__actions">
        <button type="button" className="button button--secondary" onClick={() => download('csv')} disabled={disabled}>
          Download CSV
        </button>
        <button type="button" className="button button--secondary" onClick={() => download('json')} disabled={disabled}>
          Download JSON
        </button>
      </div>
      {message && (
        <p role="status" className="muted">
          {message}
        </p>
      )}
    </div>
  )
}
