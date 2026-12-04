import { useEffect, useState } from 'react'

interface Props {
  id: string
  value: number
  max: number
  disabled?: boolean
  className?: string
  onChange: (quantity: number) => void
}

/**
 * Number input that lets the user clear the field while typing: the draft text is kept locally and only
 * whole numbers in [1, max] are reported. On blur the field snaps back to the last valid value.
 */
export default function QuantityInput({ id, value, max, disabled, className, onChange }: Props) {
  const [draft, setDraft] = useState(String(value))

  useEffect(() => setDraft(String(value)), [value])

  return (
    <input
      id={id}
      type="number"
      inputMode="numeric"
      min={1}
      max={max}
      step={1}
      value={draft}
      disabled={disabled}
      onChange={(e) => {
        setDraft(e.target.value)
        const parsed = Number(e.target.value)
        if (e.target.value !== '' && Number.isInteger(parsed) && parsed >= 1) onChange(Math.min(parsed, max))
      }}
      onBlur={() => setDraft(String(value))}
      className={className}
    />
  )
}
