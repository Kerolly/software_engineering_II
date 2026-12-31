import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, expect, it } from 'vitest'
import { Markdown } from './Markdown'

afterEach(() => {
  cleanup()
})

it('formats the text, and shows nothing that could run code or load a file', () => {
  const { container } = render(
    <Markdown>
      {'Return `6` as **sum**.\n\n<script>alert(1)</script>\n\n<img src=x onerror=alert(1)>\n\n[bad](javascript:alert(1)) ![pixel](https://evil.test/a.png)\n\n- item'}
    </Markdown>,
  )

  expect(screen.getByText('6').tagName).toBe('CODE')
  expect(screen.getByText('sum').tagName).toBe('STRONG')
  expect(screen.getByRole('listitem')).toHaveTextContent('item')
  expect(container.querySelector('script, img, [onerror]')).toBeNull()
  expect(screen.getByText('bad').getAttribute('href') ?? '').not.toContain('javascript')
})
