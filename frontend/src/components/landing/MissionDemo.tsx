import { useLanguage } from '../../i18n/languageContext'
import { CheckIcon, StarIcon } from './icons'
import { Reveal } from './Reveal'

// Sample data for the static demo (the same mission as in the prototype). Nothing here is sent anywhere.
const TESTS = ['solve([1, 2, 3, 4]) == 6', 'solve([1, 3, 5]) == 0', 'solve([-2, -4, 3]) == -6', 'solve([]) == 0']

type Token = { text: string; kind?: 'keyword' | 'function' | 'number' }

// One array of tokens per line, so the code is coloured without a syntax-highlighting library.
const CODE: Token[][] = [
  [{ text: 'def', kind: 'keyword' }, { text: ' ' }, { text: 'solve', kind: 'function' }, { text: '(numbers):' }],
  [{ text: '    total = ' }, { text: '0', kind: 'number' }],
  [{ text: '    ' }, { text: 'for', kind: 'keyword' }, { text: ' number ' }, { text: 'in', kind: 'keyword' }, { text: ' numbers:' }],
  [
    { text: '        ' },
    { text: 'if', kind: 'keyword' },
    { text: ' number % ' },
    { text: '2', kind: 'number' },
    { text: ' == ' },
    { text: '0', kind: 'number' },
    { text: ':' },
  ],
  [{ text: '            total += number' }],
  [{ text: '    ' }, { text: 'return', kind: 'keyword' }, { text: ' total' }],
]

const TOKEN_CLASS: Record<NonNullable<Token['kind']>, string> = {
  keyword: 'text-secondary',
  function: 'text-primary',
  number: 'text-warning',
}

/** A static picture of a solved mission: statement and tests on the left, code and the verdict on the right. */
export function MissionDemo() {
  const { t } = useLanguage()

  return (
    <Reveal delay={3} className="mx-auto mt-[clamp(48px,7vw,88px)] w-full max-w-[1120px] px-[max(3vw,16px)]">
      <div
        role="img"
        aria-label={t('Example: the mission Sum of even numbers, solved, with all 4 tests passed')}
        className="overflow-hidden rounded-box border border-base-300 bg-base-200 shadow-xl"
      >
        <div className="flex items-center justify-between border-b border-base-300 px-4 py-3 text-xs text-base-content/70">
          <span>
            {t('Loops')} <span aria-hidden="true">›</span>{' '}
            <b className="font-semibold text-base-content">{t('Sum of even numbers')}</b>
          </span>
          <span className="flex gap-2">
            <span className="rounded-field border border-base-300 bg-base-300 px-2.5 py-1 font-medium text-base-content">
              {t('Run')}
            </span>
            <span className="rounded-field bg-primary px-2.5 py-1 font-medium text-primary-content">{t('Submit')}</span>
          </span>
        </div>

        <div className="grid md:grid-cols-2">
          <div className="space-y-4 p-5 md:p-6">
            <div className="flex items-center gap-3 text-xs">
              <span className="flex items-center gap-1.5 font-medium text-success">
                <span className="size-1.5 rounded-full bg-success" />
                {t('Easy')}
              </span>
              <span className="flex items-center gap-1 text-[13px] font-semibold text-accent">
                <StarIcon className="size-3.5" />
                10 Stardust
              </span>
            </div>
            <h3 className="text-xl font-semibold tracking-tight">{t('Sum of even numbers')}</h3>
            <p className="text-sm leading-[1.55] text-base-content/70">
              {t('Write a function ')}
              <code className="rounded-sm bg-base-300 px-1 font-mono text-xs">solve(numbers)</code>
              {t(' that receives a list of integers and returns the sum of the even ones.')}
            </p>
            <ul className="space-y-2">
              {TESTS.map((test) => (
                <li
                  key={test}
                  className="flex items-center gap-3 rounded-field bg-success/10 px-3 py-2 font-mono text-xs"
                >
                  <span className="grid size-5 shrink-0 place-items-center rounded-full bg-success text-success-content">
                    <CheckIcon className="size-3" />
                  </span>
                  {test}
                </li>
              ))}
            </ul>
          </div>

          <div className="flex flex-col border-t border-base-300 bg-code md:border-l md:border-t-0">
            <pre className="flex-1 overflow-x-auto p-5 font-mono text-xs leading-[1.7] md:p-6">
              <code>
                {CODE.map((line, row) => (
                  <span key={row} className="block">
                    {line.map((token, i) => (
                      <span key={i} className={token.kind ? TOKEN_CLASS[token.kind] : undefined}>
                        {token.text}
                      </span>
                    ))}
                  </span>
                ))}
              </code>
            </pre>
            <div className="flex items-center gap-3 border-t border-base-300 px-5 py-4 text-sm">
              <span className="grid size-8 shrink-0 place-items-center rounded-full bg-success/15 text-success">
                <CheckIcon className="size-4" />
              </span>
              <span>
                <b className="font-semibold">{t('Accepted')}</b>
                <span className="text-base-content/70">
                  {' '}
                  · 4 {t('of')} 4 {t('tests passed')}
                </span>
              </span>
              <span className="ml-auto flex items-center gap-1 text-[13px] font-semibold text-accent">
                <StarIcon className="size-3.5" />+10 Stardust
              </span>
            </div>
          </div>
        </div>
      </div>
    </Reveal>
  )
}
