import { cleanup, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import type { ProblemPage, Summary } from '../api/generated/client/model'
import { ana } from '../test/fakeAuthService'
import { renderApp } from '../test/renderApp'

afterEach(cleanup)

const problem = (slug: string, title: string, position: number, extra: Partial<Summary> = {}): Summary => ({
  slug,
  title,
  position,
  difficulty: 'EASY',
  baseXp: 10,
  tags: ['Math'],
  solved: false,
  locked: false,
  unlockMessage: null,
  ...extra,
})

const page: ProblemPage = {
  page: 0,
  size: 100,
  totalItems: 5,
  totalPages: 1,
  items: [
    {
      id: 's1',
      name: 'Foundations',
      position: 1,
      language: 'python',
      sectors: [
        {
          id: 'a',
          name: 'Basics',
          position: 1,
          problems: [
            problem('even-or-odd', 'Even or odd', 1, { solved: true }),
            problem('leap-year', 'Leap year', 2, { tags: ['Conditionals'] }),
            problem('triangle', 'Kind of triangle', 3, {
              difficulty: 'MEDIUM',
              baseXp: 20,
              locked: true,
              unlockMessage: 'Solve 1 more Easy problem to unlock.',
            }),
          ],
        },
        { id: 'b', name: 'Loops', position: 2, problems: [problem('sum-to-n', 'Sum from 1 to n', 1)] },
      ],
    },
    {
      id: 's2',
      name: 'Core Python',
      position: 2,
      language: 'python',
      sectors: [
        {
          id: 'c',
          name: 'Files',
          position: 1,
          problems: [problem('read-file', 'Read a file', 1, { locked: true, unlockMessage: 'Solve 3 more problems in Foundations to unlock.' })],
        },
      ],
    },
  ],
}

const progress = {
  currentStreak: 12,
  longestStreak: 19,
  freezeAvailable: true,
  activity: [],
}

function server(data: ProblemPage | Error = page) {
  return (config: InternalAxiosRequestConfig) => {
    if (config.url === '/api/v1/me/progress') return progress
    if (config.url === '/api/v1/problems') {
      if (data instanceof Error) {
        const body = { title: 'Something went wrong', status: 500, detail: 'The list is down.' }
        throw new AxiosError('500', undefined, config, null, { data: body, status: 500, statusText: '', headers: {}, config })
      }
      return data
    }
  }
}

describe('Mission Control', () => {
  it('shows the stage, the sectors with their progress and the missions in order', async () => {
    renderApp('/problems', undefined, server()).report(ana)

    expect(await screen.findByRole('heading', { name: 'Mission Control' })).toBeInTheDocument()
    expect(screen.getByText(/1 of 4 missions solved in Stage 1 · Foundations/)).toBeInTheDocument()
    expect(screen.getByText('All systems go · 12 days in orbit')).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: /Foundations/ })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('button', { name: /Basics/ })).toHaveTextContent('1 of 3 solved')
    const rows = within(screen.getByRole('table')).getAllByRole('row').slice(1)
    expect(rows.map((row) => within(row).getByText(/^\d\d\.\d\d$/).textContent)).toEqual(['01.01', '01.02', '01.03', '02.01'])
  })

  it('offers the first open mission that is not solved as "Continue"', async () => {
    renderApp('/problems', undefined, server()).report(ana)

    const link = await screen.findByRole('link', { name: /Continue: Leap year/ })
    expect(link).toHaveAttribute('href', '/problems/leap-year')
  })

  it('shows a locked mission dimmed, with the reason, and without a link', async () => {
    renderApp('/problems', undefined, server()).report(ana)

    const row = (await screen.findByText('Kind of triangle')).closest('tr')!
    expect(within(row).getByText('Solve 1 more Easy problem to unlock.')).toBeInTheDocument()
    expect(within(row).queryByRole('link')).not.toBeInTheDocument()
    expect(within(row).getByText('Locked')).toBeInTheDocument()
  })

  it('filters by sector, difficulty and search, and says when nothing matches', async () => {
    renderApp('/problems', undefined, server()).report(ana)
    const user = userEvent.setup()
    await screen.findByRole('table')

    await user.click(screen.getByRole('button', { name: /Loops/ }))
    expect(screen.getByText('Showing 1 of 4 missions')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Loops/ }))
    await user.click(screen.getByRole('button', { name: 'Medium' }))
    expect(screen.getByText('Showing 1 of 4 missions')).toBeInTheDocument()
    expect(screen.getByText('Kind of triangle')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'All' }))
    await user.type(screen.getByRole('searchbox', { name: 'Search missions' }), 'zzz')
    expect(screen.getByText('No missions match. Try clearing a filter.')).toBeInTheDocument()
  })

  it('filters by tag', async () => {
    renderApp('/problems', undefined, server()).report(ana)
    const user = userEvent.setup()
    await screen.findByRole('table')

    await user.click(screen.getByRole('button', { name: /Conditionals/ }))

    expect(screen.getByText('Showing 1 of 4 missions')).toBeInTheDocument()
    // Only the table: the mission of the day depends on the date and can show the same title.
    expect(within(screen.getByRole('table')).getByText('Leap year')).toBeInTheDocument()
  })

  it('sorts by Stardust, the most first', async () => {
    renderApp('/problems', undefined, server()).report(ana)
    const user = userEvent.setup()
    await screen.findByRole('table')

    await user.selectOptions(screen.getByRole('combobox', { name: 'Sort' }), 'xp')

    const first = within(screen.getByRole('table')).getAllByRole('row')[1]
    expect(within(first).getByText('Kind of triangle')).toBeInTheDocument()
  })

  it('opens the "/" key in the search box', async () => {
    renderApp('/problems', undefined, server()).report(ana)
    const user = userEvent.setup()
    await screen.findByRole('table')

    await user.keyboard('/')

    expect(screen.getByRole('searchbox', { name: 'Search missions' })).toHaveFocus()
  })

  it('closes a stage whose missions are all locked, and says what opens it', async () => {
    renderApp('/problems', undefined, server()).report(ana)
    const user = userEvent.setup()
    await screen.findByRole('table')

    await user.click(screen.getByRole('tab', { name: /Core Python/ }))

    expect(screen.getByText('Opens after Foundations')).toBeInTheDocument()
    expect(screen.getByText('Solve 3 more problems in Foundations to unlock.', { selector: 'p' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Files/ })).not.toBeInTheDocument()
  })

  it('shows the next stages of the course, closed, while the list below stays on the open stage', async () => {
    const onlyFirst = { ...page, items: [page.items![0]] }
    renderApp('/problems', undefined, server(onlyFirst)).report(ana)
    const user = userEvent.setup()
    await screen.findByRole('table')

    await user.click(screen.getByRole('tab', { name: /Algorithms/ }))

    expect(screen.getByText('Linear and binary search')).toBeInTheDocument()
    expect(screen.getByText(/Opens after Core Python/, { selector: 'p' })).toBeInTheDocument()
    expect(within(screen.getByRole('table')).getByText('Even or odd')).toBeInTheDocument()
  })

  it('shows what is not available yet, without invented numbers', async () => {
    renderApp('/problems', undefined, server()).report(ana)
    await screen.findByRole('table')

    expect(screen.getByText('Daily transmission')).toBeInTheDocument()
    expect(screen.getByText(/^Resets in \d+ h$/)).toBeInTheDocument()
    expect(screen.getByText('0 missions')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: 'Save mission' })[0]).toBeDisabled()
  })

  it('suggests one open mission as the mission of the day, and links to it', async () => {
    renderApp('/problems', undefined, server()).report(ana)
    await screen.findByRole('table')

    const link = screen.getByRole('link', { name: /Accept mission/ })

    expect(link.getAttribute('href')).toMatch(/^\/problems\/(even-or-odd|leap-year|sum-to-n)$/)
  })

  it('explains an empty catalog', async () => {
    const empty = { items: [], page: 0, size: 100, totalItems: 0, totalPages: 0 }
    renderApp('/problems', undefined, server(empty)).report(ana)

    expect(await screen.findByText('No missions are published yet. Come back soon.')).toBeInTheDocument()
  })

  it('shows the reason when the list cannot be loaded, and can try again', async () => {
    renderApp('/problems', undefined, server(new Error('down'))).report(ana)

    expect(await screen.findByText('The list is down.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })

  it('asks for the next page until it has every mission', async () => {
    const first: ProblemPage = { ...page, totalPages: 2, items: [page.items![0]] }
    const second: ProblemPage = { ...page, page: 1, totalPages: 2, items: [page.items![1]] }
    const { requests, report } = renderApp('/problems', undefined, (config) => {
      if (config.url === '/api/v1/problems') return config.params.page === 0 ? first : second
      return progress
    })
    report(ana)

    expect(await screen.findByRole('tab', { name: /Core Python/ })).toBeInTheDocument()
    const pages = requests.filter((request) => request.url === '/api/v1/problems').map((request) => request.params.page)
    expect(pages).toEqual([0, 1])
  })
})
