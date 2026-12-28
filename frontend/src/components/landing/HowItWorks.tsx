import { useRef, useState } from 'react'
import { useLanguage } from '../../i18n/languageContext'
import { highlightPython, type CodeToken } from './highlightPython'
import { CheckIcon, StarIcon } from './icons'
import { STORY_MISSION, STORY_SOLUTION, STORY_STEPS, STORY_TESTS } from './landingData'
import { storyState } from './storyProgress'
import { useScrollProgress } from './useScrollProgress'

const TOKEN_CLASS: Record<NonNullable<CodeToken['kind']>, string> = {
  keyword: 'text-secondary',
  function: 'text-primary',
  number: 'text-warning',
}

function prefersReducedMotion() {
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

/**
 * "How it works": three steps next to a picture of a mission being solved.
 * On wide screens the section is tall and the content sticks while the user scrolls: the step changes,
 * the code is typed and the tests turn green. On narrow screens the same happens as the section crosses the screen.
 * With "reduce motion" there is no animation: all three steps are listed and the picture shows the finished mission.
 */
export function HowItWorks() {
  const { t } = useLanguage()
  const sectionRef = useRef<HTMLElement>(null)
  const [reduced] = useState(prefersReducedMotion)
  const progress = useScrollProgress(sectionRef, !reduced)
  const { step, typed, passed, bars } = storyState(reduced ? 1 : progress)

  const accepted = passed >= STORY_TESTS.length
  const verdict = accepted
    ? null
    : passed > 0
      ? `${t('Running tests…')} ${passed} ${t('of')} ${STORY_TESTS.length}`
      : step === 1
        ? t('Writing code…')
        : t('Waiting for your code')

  return (
    <section
      ref={sectionRef}
      id="how-it-works"
      aria-label={t('How it works')}
      className={reduced ? 'scroll-mt-16 py-16' : 'relative scroll-mt-16 min-[901px]:h-[330vh]'}
    >
      <div
        className={`mx-auto grid w-full max-w-[1400px] gap-10 px-[max(3vw,16px)] py-12 min-[901px]:grid-cols-[0.8fr_1.2fr] min-[901px]:items-center min-[901px]:gap-16 ${
          reduced ? '' : 'min-[901px]:sticky min-[901px]:top-16 min-[901px]:h-[calc(100vh-4rem)] min-[901px]:py-6'
        }`}
      >
        <div className={reduced ? 'space-y-10' : 'relative min-[901px]:min-h-[300px]'}>
          {STORY_STEPS.map((item, i) => {
            const active = reduced || i === step
            return (
              <div
                key={item.title}
                aria-current={!reduced && active ? 'step' : undefined}
                className={[
                  'transition-[opacity,transform] duration-500 ease-kodeling',
                  reduced ? '' : 'min-[901px]:absolute min-[901px]:inset-x-0 min-[901px]:top-0',
                  active ? 'block opacity-100' : 'hidden translate-y-4 opacity-0 pointer-events-none min-[901px]:block',
                ].join(' ')}
              >
                <div className="mb-3.5 text-[17px] font-semibold text-primary">
                  {t('Step')} {i + 1}
                </div>
                <h3 className="text-[34px] font-bold leading-[1.05] tracking-[-0.035em] md:text-5xl">{t(item.title)}</h3>
                <p className="mt-4 max-w-[440px] text-[17px] leading-[1.55] text-base-content/70 md:text-xl">
                  {t(item.text)}
                </p>
              </div>
            )
          })}

          {!reduced && (
            <div
              aria-hidden="true"
              className="mt-6 flex max-w-[220px] gap-1.5 min-[901px]:absolute min-[901px]:inset-x-0 min-[901px]:-bottom-14 min-[901px]:mt-0"
            >
              {bars.map((fill, i) => (
                <span key={i} className="relative h-[3px] flex-1 overflow-hidden rounded-full bg-base-300">
                  <span
                    className="absolute inset-0 origin-left bg-base-content"
                    style={{ transform: `scaleX(${fill})` }}
                  />
                </span>
              ))}
            </div>
          )}
        </div>

        <div
          role="img"
          aria-label={t('Picture of the mission Sum of even numbers: the brief, the code and the tests')}
          className="overflow-hidden rounded-box border border-base-300 bg-base-200 shadow-xl"
        >
          <div
            className={`space-y-2 border-b border-base-300 px-6 py-5 transition-colors duration-500 ${
              step === 0 && !reduced ? 'bg-primary/10' : ''
            }`}
          >
            <div className="flex items-center gap-3 text-xs">
              <span className="flex items-center gap-1.5 font-medium text-success">
                <span className="size-1.5 rounded-full bg-success" />
                {t(STORY_MISSION.difficulty)}
              </span>
              <span className="flex items-center gap-1 text-accent">
                <StarIcon className="size-3.5" />
                {STORY_MISSION.stardust} Stardust
              </span>
            </div>
            <h4 className="text-xl font-semibold tracking-tight">{t(STORY_MISSION.title)}</h4>
            <p className="text-sm text-base-content/70">
              {t(STORY_MISSION.statement[0])}
              <code className="rounded-sm bg-base-300 px-1 font-mono text-xs">{STORY_MISSION.statement[1]}</code>
              {STORY_MISSION.statement[2]}
            </p>
          </div>

          <pre className="min-h-[210px] overflow-x-auto bg-code p-6 font-mono text-xs leading-[1.7]">
            <code>
              {highlightPython(STORY_SOLUTION.slice(0, typed)).map((token, i) => (
                <span key={i} className={token.kind ? TOKEN_CLASS[token.kind] : undefined}>
                  {token.text}
                </span>
              ))}
              {typed < STORY_SOLUTION.length && !reduced && (
                <span className="ml-px inline-block h-[1.1em] w-0.5 animate-pulse bg-primary align-middle" />
              )}
            </code>
          </pre>

          <ul className="grid gap-2 border-t border-base-300 px-5 py-4 sm:grid-cols-2">
            {STORY_TESTS.map((test, i) => {
              const pass = i < passed
              return (
                <li
                  key={test}
                  data-pass={pass}
                  className={`flex items-center gap-3 truncate rounded-field px-3 py-2 font-mono text-xs transition-colors duration-300 ${
                    pass ? 'bg-success/10' : 'bg-base-300'
                  }`}
                >
                  <span
                    className={`grid size-5 shrink-0 place-items-center rounded-full ${
                      pass ? 'bg-success text-success-content' : 'border border-base-content/30'
                    }`}
                  >
                    {pass && <CheckIcon className="size-3" />}
                  </span>
                  <span className="truncate">{test}</span>
                </li>
              )
            })}
          </ul>

          <div className="flex items-center gap-3 border-t border-base-300 px-5 py-4 text-sm">
            <span
              className={`grid size-8 shrink-0 place-items-center rounded-full ${
                accepted ? 'bg-success/15 text-success' : 'bg-base-300 text-base-content/60'
              }`}
            >
              <CheckIcon className="size-4" />
            </span>
            <span aria-live="off">
              {accepted ? (
                <>
                  <b className="font-semibold">{t('Accepted')}</b>
                  <span className="text-base-content/70">
                    {' '}
                    · {STORY_TESTS.length} {t('of')} {STORY_TESTS.length} {t('tests passed')}
                  </span>
                </>
              ) : (
                <span className="text-base-content/70">{verdict}</span>
              )}
            </span>
            {accepted && (
              <span className="ml-auto flex items-center gap-1 text-xs text-accent">
                <StarIcon className="size-3.5" />+{STORY_MISSION.stardust} Stardust
              </span>
            )}
          </div>
        </div>
      </div>
    </section>
  )
}
