import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ThemeToggle } from './ThemeToggle'

afterEach(() => {
  cleanup()
})

describe('ThemeToggle', () => {
  it('offers the other theme and calls onToggle when clicked', async () => {
    const onToggle = vi.fn()
    const { rerender } = render(<ThemeToggle theme="kodeling-dark" onToggle={onToggle} />)

    await userEvent.click(screen.getByRole('button', { name: 'Switch to light theme' }))
    expect(onToggle).toHaveBeenCalledOnce()

    rerender(<ThemeToggle theme="kodeling-light" onToggle={onToggle} />)
    expect(screen.getByRole('button', { name: 'Switch to dark theme' })).toBeInTheDocument()
  })
})
