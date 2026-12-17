import type { InputHTMLAttributes, Ref } from 'react'

interface AuthFieldProps extends InputHTMLAttributes<HTMLInputElement> {
  id: string
  label: string
  /** The message under the field. When it is set, the field is marked as invalid. */
  error?: string
  ref?: Ref<HTMLInputElement>
}

/** A label, an input and the message about it, as one block of a form. */
export function AuthField({ id, label, error, ref, className, ...input }: AuthFieldProps) {
  const errorId = `${id}-error`

  return (
    <div className="mb-3.5">
      <label htmlFor={id} className="mb-1.5 block text-sm font-medium">
        {label}
      </label>
      <input
        id={id}
        ref={ref}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? errorId : undefined}
        className={`input h-12 w-full rounded-lg border-transparent bg-base-300 text-base focus:[--input-color:var(--color-primary)]! ${
          error ? 'input-error' : ''
        } ${className ?? ''}`}
        {...input}
      />
      {error && (
        <p id={errorId} className="mt-1.5 text-sm text-error">
          {error}
        </p>
      )}
    </div>
  )
}
