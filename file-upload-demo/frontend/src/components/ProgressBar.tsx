interface Props {
  percent: number
  label?: string
}

export default function ProgressBar({ percent, label }: Props) {
  const clamped = Math.min(100, Math.max(0, percent))
  return (
    <div className="progress">
      <div className="progress-track">
        <div className="progress-fill" style={{ width: `${clamped}%` }} />
      </div>
      <span className="progress-label">
        {clamped.toFixed(0)}%{label ? ` · ${label}` : ''}
      </span>
    </div>
  )
}
