import { useEffect, useRef, useState } from 'react'
import { useLanguage } from '../../i18n/languageContext'
import { CheckIcon, StarIcon } from './icons'
import { PATCHES, RANKS, SAMPLE_STARDUST } from './landingData'
import { ladderPosition } from './ladder'
import { PatchBadge } from './PatchBadge'
import { Reveal } from './Reveal'

function prefersReducedMotion() {
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

/**
 * "Six ranks, from Cadet to Commander": a ladder of the ranks with an example learner on it,
 * then the six mission patches. The line of the ladder fills when it scrolls into view (at once with "reduce motion").
 */
export function Ranks() {
  const { t } = useLanguage()
  const ladderRef = useRef<HTMLDivElement>(null)
  const [visible, setVisible] = useState(prefersReducedMotion)
  const { current, progress } = ladderPosition(SAMPLE_STARDUST)

  useEffect(() => {
    const ladder = ladderRef.current
    if (!ladder || visible || typeof IntersectionObserver === 'undefined') return
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) {
          setVisible(true)
          observer.disconnect()
        }
      },
      { threshold: 0.4 },
    )
    observer.observe(ladder)
    return () => observer.disconnect()
  }, [visible])

  return (
    <section id="ranks" aria-label={t('Ranks')} className="scroll-mt-16 pb-[clamp(80px,11vw,150px)]">
      <div className="mx-auto w-full max-w-[1400px] px-[max(3vw,16px)]">
        <Reveal>
          <p className="mb-3 text-[17px] font-semibold text-primary">{t('Progression')}</p>
          <h2 className="text-[clamp(34px,5vw,56px)] font-semibold leading-[1.05] tracking-[-0.04em]">
            {t('Six ranks, from Cadet to Commander.')}
          </h2>
          <p className="mt-[18px] max-w-[620px] text-[clamp(17px,1.8vw,21px)] text-muted">
            {t(
              'Every solved mission earns Stardust. Use a hint and you earn a little less, so the rank you hold says something.',
            )}
          </p>
        </Reveal>

        <Reveal>
          <div
            ref={ladderRef}
            role="list"
            aria-label={t('Ranks')}
            style={{ '--progress': progress } as React.CSSProperties}
            className="relative mt-10 grid grid-cols-1 gap-[18px] min-[761px]:mt-16 min-[761px]:grid-cols-6 min-[761px]:gap-0"
          >
            {/* The grey line, and on top of it the coloured part that fills up to the learner's rank. */}
            <div
              aria-hidden="true"
              className="absolute bottom-[22px] left-[21px] top-[22px] w-0.5 rounded-[1px] bg-base-content/20 min-[761px]:inset-x-[calc(100%/12)] min-[761px]:bottom-auto min-[761px]:left-[calc(100%/12)] min-[761px]:right-[calc(100%/12)] min-[761px]:top-[21px] min-[761px]:h-0.5 min-[761px]:w-auto"
            >
              <b
                className={`absolute inset-0 origin-top rounded-[1px] bg-primary transition-transform duration-[1600ms] delay-200 ease-out motion-reduce:transition-none min-[761px]:origin-left ${
                  visible
                    ? 'scale-y-[var(--progress)] min-[761px]:scale-x-[var(--progress)] min-[761px]:scale-y-100'
                    : 'scale-y-0 min-[761px]:scale-x-0 min-[761px]:scale-y-100'
                }`}
              />
            </div>

            {RANKS.map((rank, index) => {
              const reached = index < current
              const here = index === current
              return (
                <div
                  key={rank.name}
                  role="listitem"
                  aria-current={here ? 'step' : undefined}
                  className="relative grid grid-cols-[44px_1fr_auto] items-center gap-4 min-[761px]:block min-[761px]:px-1.5 min-[761px]:text-center"
                >
                  <div
                    className={`grid size-11 place-items-center rounded-full min-[761px]:mx-auto ${
                      reached
                        ? 'bg-primary text-primary-content'
                        : here
                          ? 'bg-base-100 text-primary shadow-[inset_0_0_0_2px_var(--color-primary),0_0_0_6px_color-mix(in_srgb,var(--color-primary)_12%,transparent)]'
                          : 'bg-base-100 text-subtle shadow-[inset_0_0_0_2px_color-mix(in_srgb,var(--color-base-content)_20%,transparent)]'
                    }`}
                  >
                    {reached ? (
                      <CheckIcon className="size-4" />
                    ) : here ? (
                      <StarIcon className="size-4" />
                    ) : (
                      <span className="text-[13px] font-semibold">{index + 1}</span>
                    )}
                  </div>
                  <b className="text-lg font-semibold min-[761px]:mt-4 min-[761px]:block">{t(rank.name)}</b>
                  <span className="text-sm tabular-nums text-muted">{rank.stardust} Stardust</span>
                </div>
              )
            })}
          </div>
        </Reveal>

        <Reveal className="mt-14 grid items-center gap-8 border-t border-line pt-10 min-[901px]:grid-cols-[minmax(0,300px)_minmax(0,1fr)]">
          <div>
            <h3 className="text-[22px] font-semibold tracking-[-0.025em]">{t('And six patches to stitch.')}</h3>
            <p className="mt-2 text-[15px] leading-[1.55] text-muted">
              {t(
                'Earned for real milestones: your first launch, ten Easy missions, a week in orbit, a whole sector done.',
              )}
            </p>
          </div>
          <ul className="grid grid-cols-3 gap-3 min-[901px]:grid-cols-6">
            {PATCHES.map((name, index) => (
              <li key={name} className="group flex flex-col items-center gap-2.5 text-center">
                <PatchBadge index={index} />
                <p className="text-[13px] font-medium leading-[1.3]">
                  <span className="mb-0.5 block font-mono text-[10.5px] font-medium tracking-[0.08em] text-subtle">
                    KD-0{index + 1}
                  </span>
                  {t(name)}
                </p>
              </li>
            ))}
          </ul>
        </Reveal>
      </div>
    </section>
  )
}
