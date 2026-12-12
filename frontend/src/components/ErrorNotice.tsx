import type { ApiError } from '../api/client'

interface ErrorNoticeProps {
  error: ApiError
  onRetry?: () => void
  retryLabel?: string
}

/** Shows a failure as text only: messages and details are never rendered as HTML. */
export function ErrorNotice({ error, onRetry, retryLabel = 'Try again' }: ErrorNoticeProps) {
  return (
    <div className="notice notice--error" role="alert">
      <p className="notice__title">{error.message}</p>
      <p className="notice__code">Error code: {error.code}</p>
      {error.details.length > 0 && (
        <ul className="notice__list">
          {error.details.map((detail, i) => (
            <li key={`${i}-${detail}`}>{detail}</li>
          ))}
        </ul>
      )}
      {onRetry && (
        <button type="button" className="button button--secondary" onClick={onRetry}>
          {retryLabel}
        </button>
      )}
    </div>
  )
}
