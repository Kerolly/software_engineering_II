import { cleanup, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { listAdminProblems, resetMockData } from '../../api/mock/adminApi'
import { ana } from '../../test/fakeAuthService'
import { learner, renderApp } from '../../test/renderApp'

beforeEach(resetMockData)
afterEach(() => {
  cleanup()
})

const admin = { ...learner, id: 'me', role: 'ADMIN' as const }
const settings = {
  settings: [
    { key: 'easyXp', group: 'SCORING', value: 10 },
    { key: 'mediumXp', group: 'SCORING', value: 20 },
    { key: 'hardXp', group: 'SCORING', value: 40 },
    { key: 'hintXpPenaltyPercent', group: 'SCORING', value: 25 },
    { key: 'maxHintsPerProblem', group: 'SCORING', value: 3 },
  ],
  badges: [],
}

function open(path: string, me: typeof admin = admin) {
  renderApp(path, me, () => settings).report(ana)
  return userEvent.setup()
}
const row = async (name: string) => (await screen.findByRole('button', { name })).closest('tr')!

describe('admin users', () => {
  it('searches, and says when nobody matches', async () => {
    const user = open('/admin/users')
    await row('AstralCoder')
    expect(screen.getByRole('note')).toHaveTextContent('Sample data')

    await user.type(screen.getByRole('searchbox'), 'quasar@')
    await waitFor(() => expect(screen.queryByRole('button', { name: 'AstralCoder' })).not.toBeInTheDocument())
    expect(screen.getByRole('button', { name: 'Quasar' })).toBeInTheDocument()

    await user.type(screen.getByRole('searchbox'), 'x')
    expect(await screen.findByText('No users match.')).toBeInTheDocument()
  })

  it('blocks only after the reason is confirmed, and unblocks', async () => {
    const user = open('/admin/users')
    await user.click(await screen.findByRole('button', { name: 'Block AstralCoder' }))
    const details = screen.getByRole('complementary', { name: 'User details' })
    await user.selectOptions(await within(details).findByLabelText('Reason'), 'Abusive content')
    expect(await row('AstralCoder')).toHaveTextContent('Active')

    await user.type(within(details).getByLabelText(/Note/), 'Rude names')
    await user.click(within(details).getByRole('button', { name: 'Block the account of AstralCoder' }))
    expect(await within(details).findByText('Reason: Abusive content · Rude names')).toBeInTheDocument()
    await waitFor(async () => expect(await row('AstralCoder')).toHaveTextContent('Blocked'))

    await user.click(within(details).getByRole('button', { name: 'Unblock AstralCoder' }))
    await waitFor(() => expect(within(details).queryByText(/Abusive content/)).not.toBeInTheDocument())
  })

  it('refuses to demote the last admin, until there is another one', async () => {
    const user = open('/admin/users')
    await user.click(await screen.findByRole('button', { name: 'Demote ZenithAdmin' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('The last active admin cannot be demoted.')

    await user.click(within(await row('Quasar')).getByRole('button', { name: 'Make Quasar an admin' }))
    await within(await row('Quasar')).findByRole('button', { name: 'Demote Quasar' })
    await user.click(within(await row('ZenithAdmin')).getByRole('button', { name: 'Demote ZenithAdmin' }))
    await within(await row('ZenithAdmin')).findByRole('button', { name: 'Make ZenithAdmin an admin' })
  })

  it('offers no action on your own account', async () => {
    const user = open('/admin/users', { ...admin, id: 'user-Quasar' })
    await user.click(await row('Quasar'))
    expect(await screen.findByText(/You cannot block or demote yourself/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Block Quasar' })).not.toBeInTheDocument()
  })
})

describe('admin curriculum', () => {
  it('adds, renames, moves and archives a sector', async () => {
    const user = open('/admin/curriculum')
    const stage = await screen.findByRole('region', { name: 'Foundations' })
    const names = () => within(stage).getAllByRole('listitem').map((item) => item.querySelector('b')?.textContent).filter(Boolean)
    const choose = async (item: string, action: string) => {
      const menu = within(stage).getByLabelText(`More actions for ${item}`).closest('details')!
      await user.click(within(menu).getByLabelText(`More actions for ${item}`))
      await user.click(within(menu).getByRole('button', { name: action }))
    }

    await user.click(within(stage).getByRole('button', { name: 'Add a sector to Foundations' }))
    await user.type(screen.getByLabelText('Name'), 'loops')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('"loops" already exists here.')
    await user.clear(screen.getByLabelText('Name'))
    await user.type(screen.getByLabelText('Name'), 'Sets{Enter}')
    await waitFor(() => expect(names().at(-1)).toBe('Sets'))

    await choose('Sets', 'Rename')
    await user.clear(screen.getByLabelText('Name'))
    await user.type(screen.getByLabelText('Name'), 'Tuples{Enter}')
    await waitFor(() => expect(names().at(-1)).toBe('Tuples'))

    await choose('Tuples', 'Move up')
    await waitFor(() => expect(names().slice(-2)).toEqual(['Tuples', 'Functions']))

    await choose('Tuples', 'Archive')
    await user.click(within(screen.getByRole('dialog', { name: 'Archive Tuples?' })).getByRole('button', { name: 'Archive' }))
    expect(await within(stage).findByText('Archived')).toBeInTheDocument()
  })

  it('does not open a stage without published problems', async () => {
    const user = open('/admin/curriculum')
    await user.click(await screen.findByRole('button', { name: 'Open Core Python for learners' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Add published problems before this stage can go live.')
  })
})

describe('admin problems', () => {
  it('publishes a draft only after its reference solution was run, and archives it', async () => {
    const user = open('/admin/problems')
    await user.click(await row('Collatz steps'))
    const details = screen.getByRole('complementary', { name: 'Problem details' })
    const published = await within(details).findByRole('button', { name: 'Published' })
    expect(published).toBeDisabled()

    await user.click(within(details).getByRole('button', { name: 'Dry run reference' }))
    expect(await within(details).findByText(/4 of 4 tests pass/)).toHaveTextContent('simulated')
    await waitFor(() => expect(published).toBeEnabled())
    await user.click(published)
    await waitFor(async () => expect(await row('Collatz steps')).toHaveTextContent('Published'))
    expect(within(details).getByRole('button', { name: 'Draft' })).toBeDisabled()

    await user.click(within(details).getByRole('button', { name: 'Archived' }))
    await waitFor(async () => expect(await row('Collatz steps')).toHaveTextContent('Archived'))
  })

  it('writes a new problem in the chosen sector, from an empty page to published', async () => {
    const user = open('/admin/problems/new?sector=sector-Loops')
    await user.type(await screen.findByLabelText('Title'), 'Count down')
    expect(screen.getByLabelText(/Slug/)).toHaveValue('count-down')
    expect(screen.getByLabelText('Position')).toHaveValue(5)
    const publish = screen.getByRole('button', { name: 'Publish' })

    await user.type(screen.getByLabelText('Statement'), 'Count **down**.')
    await user.click(screen.getByRole('button', { name: 'Add test' }))
    await user.click(screen.getByRole('button', { name: 'Add test' }))
    for (const n of [1, 2, 3]) {
      await user.type(screen.getByLabelText(`args of test ${n}`), `[[${n}]`)
      await user.type(screen.getByLabelText(`expected of test ${n}`), `${n}`)
      await user.type(screen.getByLabelText(`description of test ${n}`), `case ${n}`)
    }
    await user.type(screen.getByLabelText('Hint 1'), 'Use a loop')
    await user.click(screen.getByLabelText(/Reference solution/))
    await user.paste('def solve(n):\n    return n')
    expect(publish).toBeDisabled()

    await user.click(screen.getByRole('button', { name: 'Dry run reference' }))
    expect(await screen.findByText(/3 of 3 tests pass/)).toBeInTheDocument()
    expect(screen.getByLabelText('Title')).toHaveValue('Count down')
    await waitFor(() => expect(publish).toBeEnabled())

    // Another solution was not checked, so it cannot be published.
    await user.type(screen.getByLabelText(/Reference solution/), ' ')
    expect(publish).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Discard' }))
    await user.click(publish)

    expect(await screen.findByRole('heading', { name: 'Problems' })).toBeInTheDocument()
    expect(await row('Count down')).toHaveTextContent('02.05')
    expect(await row('Count down')).toHaveTextContent('Published')
  })

  it('keeps learners on the published content while a draft is saved', async () => {
    const user = open('/admin/problems/sum-of-evens')
    const title = await screen.findByLabelText('Title')
    await user.type(title, ' v2')
    expect(screen.getByLabelText(/Slug/)).toHaveValue('sum-of-evens')
    await user.click(screen.getByRole('button', { name: 'Save draft' }))
    expect(await screen.findByText('Draft saved.')).toBeInTheDocument()

    const { items } = await listAdminProblems({ search: 'sum-of-evens' })
    expect(items).toMatchObject([{ title: 'Sum of even numbers', status: 'PUBLISHED', hasDraftChanges: true }])
  })

  it('keeps what was typed when the admin leaves the editor, and refuses a taken place', async () => {
    const user = open('/admin/problems/even-or-odd')
    await user.clear(await screen.findByLabelText('Position'))
    await user.type(screen.getByLabelText('Position'), '5')
    await user.click(screen.getByRole('button', { name: 'Problems' }))
    await user.click(await screen.findByRole('button', { name: 'Edit Even or odd' }))
    expect(await screen.findByLabelText('Position')).toHaveValue(5)

    await user.click(screen.getByRole('button', { name: 'Save draft' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('already taken by "Kind of triangle"')
    await user.click(screen.getByRole('button', { name: 'Discard' }))
    expect(screen.getByLabelText('Position')).toHaveValue(1)
  })

  it('makes no draft by running a published problem, and forgives an edit that was undone', async () => {
    const user = open('/admin/problems/sum-of-evens')
    await user.type(await screen.findByLabelText('expected of test 1'), '7')
    expect(screen.getByRole('button', { name: 'Publish changes' })).toBeDisabled()
    await user.type(screen.getByLabelText('expected of test 1'), '{Backspace}')
    expect(screen.getByRole('button', { name: 'Publish changes' })).toBeEnabled()

    await user.click(screen.getByRole('button', { name: 'Dry run reference' }))
    expect(await screen.findByText(/4 of 4 tests pass/)).toBeInTheDocument()
    const { items } = await listAdminProblems({ search: 'sum-of-evens' })
    expect(items).toMatchObject([{ hasDraftChanges: false, isReferenceValidated: true }])
  })

  it('moves an unfinished new problem to the sector that was asked for', async () => {
    const user = open('/admin/problems/new?sector=sector-Loops')
    await user.type(await screen.findByLabelText('Title'), 'Half done')
    await user.click(screen.getByRole('link', { name: 'Curriculum' }))
    await user.click(await screen.findByRole('button', { name: 'Add a problem to Files' }))

    expect(await screen.findByLabelText('Title')).toHaveValue('Half done')
    expect(screen.getByLabelText('Sector')).toHaveDisplayValue('07 · Files')
    expect(screen.getByLabelText('Position')).toHaveValue(1)
    await user.click(screen.getByRole('button', { name: 'Discard' }))
  })

  it('keeps the preview open when a dry run saves a new problem', async () => {
    const user = open('/admin/problems/new')
    await user.type(await screen.findByLabelText('Title'), 'Fresh')
    await user.click(screen.getByLabelText(/Reference solution/))
    await user.paste('def solve():\n    return 1')
    await user.click(screen.getByRole('button', { name: 'Preview' }))
    const preview = screen.getByRole('dialog', { name: 'Learner preview' })
    await user.click(within(preview).getByRole('button', { name: 'Dry run reference' }))
    expect(await within(preview).findByText(/0 of 0 tests pass/)).toBeInTheDocument()
    expect(preview).toBeInTheDocument()
  })

  it('previews what is typed, with hints that lower the reward', async () => {
    const user = open('/admin/problems/sum-of-evens?preview')
    const preview = await screen.findByRole('dialog', { name: 'Learner preview' })
    expect(within(preview).getByText('sum of the even ones').tagName).toBe('STRONG')
    expect(within(preview).queryByText(/total \+= number/)).not.toBeInTheDocument()
    expect(await within(preview).findByText('10 Stardust')).toBeInTheDocument()

    await user.click(within(preview).getByText(/Hint 1/))
    await user.click(within(preview).getByRole('button', { name: 'Reveal hint 1' }))
    expect(within(preview).getByText('7 Stardust')).toBeInTheDocument()
    expect(within(preview).getByText(/keep a running total/)).toBeInTheDocument()

    await user.click(within(preview).getByRole('button', { name: 'Back to editor' }))
    expect(screen.queryByRole('dialog', { name: 'Learner preview' })).not.toBeInTheDocument()
  })
})
