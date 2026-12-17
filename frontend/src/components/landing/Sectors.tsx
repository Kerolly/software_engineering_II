import { useRef, type KeyboardEvent } from 'react'
import { ChevronLeftIcon, ChevronRightIcon } from './icons'
import { LANGUAGES, SECTORS, STAGES } from './landingData'
import { SectorPlanet } from './SectorPlanet'

function prefersReducedMotion() {
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

/**
 * "A path that builds on itself": the six sectors of Stage 1 as cards in a row that scrolls sideways,
 * and under it the stages ahead and the languages (only Python for now).
 */
export function Sectors() {
  const railRef = useRef<HTMLDivElement>(null)

  function scrollRail(direction: -1 | 1) {
    const rail = railRef.current
    const card = rail?.querySelector('article')
    if (!rail || !card) return
    rail.scrollBy({ left: direction * (card.offsetWidth + 20), behavior: prefersReducedMotion() ? 'auto' : 'smooth' })
  }

  function handleKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key !== 'ArrowRight' && event.key !== 'ArrowLeft') return
    event.preventDefault()
    scrollRail(event.key === 'ArrowRight' ? 1 : -1)
  }

  return (
    <section id="map" aria-label="Sectors" className="scroll-mt-16 py-16">
      <div className="mx-auto flex w-full max-w-[1400px] flex-wrap items-end justify-between gap-6 px-[max(3vw,16px)]">
        <div>
          <p className="mb-3 text-[17px] font-semibold text-primary">Python · Stage 1 · Foundations</p>
          <h2 className="text-[clamp(34px,5vw,56px)] font-semibold leading-[1.05] tracking-[-0.04em]">
            A path that builds on itself.
          </h2>
          <p className="mt-[18px] max-w-[620px] text-[clamp(17px,1.8vw,21px)] text-muted">
            Six sectors, from your first variable to your own functions. Medium missions open once you have solved 10
            Easy ones.
          </p>
        </div>
        <div className="flex gap-2.5 max-[600px]:hidden">
          <button
            type="button"
            onClick={() => scrollRail(-1)}
            aria-label="Previous sector"
            className="btn btn-circle size-11 min-h-11 border-0 bg-base-300"
          >
            <ChevronLeftIcon className="size-5" />
          </button>
          <button
            type="button"
            onClick={() => scrollRail(1)}
            aria-label="Next sector"
            className="btn btn-circle size-11 min-h-11 border-0 bg-base-300"
          >
            <ChevronRightIcon className="size-5" />
          </button>
        </div>
      </div>

      <div
        ref={railRef}
        tabIndex={0}
        role="group"
        aria-label="Sector cards"
        onKeyDown={handleKeyDown}
        className="mt-2 flex snap-x snap-mandatory gap-5 overflow-x-auto scroll-pl-[max(3vw,16px)] px-[max(3vw,16px)] pb-6 pt-11 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
      >
        {SECTORS.map((sector) => (
          <article
            key={sector.number}
            className={`relative flex h-[440px] flex-[0_0_min(340px,82vw)] snap-start flex-col overflow-hidden rounded-2xl p-[30px] transition-transform duration-500 hover:-translate-y-1 motion-reduce:transition-none motion-reduce:hover:translate-y-0 ${
              sector.dark
                ? 'bg-[linear-gradient(160deg,#0f2443,#141a3f)] text-[#eef2f8]'
                : 'bg-base-200 ring-1 ring-base-content/10'
            }`}
          >
            <div className="absolute right-[34px] top-[34px]">
              <SectorPlanet look={sector.planet} />
            </div>
            <span className={`text-sm ${sector.dark ? 'text-[#a3b1c6]' : 'text-muted'}`}>Sector {sector.number}</span>
            <h3 className="mt-1.5 text-[28px] font-semibold leading-tight">{sector.name}</h3>
            <p className={`mt-2.5 text-[15px] ${sector.dark ? 'text-[#a3b1c6]' : 'text-muted'}`}>{sector.description}</p>
            <div
              aria-hidden="true"
              className={`mb-6 mt-auto font-mono text-[72px] font-medium leading-none tracking-[-0.04em] ${
                sector.dark ? 'text-[#7dd3fc]' : 'text-primary'
              }`}
            >
              {sector.glyph}
            </div>
            <div
              className={`flex items-center justify-between border-t pt-[18px] text-sm ${
                sector.dark ? 'border-white/12 text-[#a3b1c6]' : 'border-base-content/10 text-muted'
              }`}
            >
              <span>{sector.missions} missions</span>
              <ChevronRightIcon />
            </div>
          </article>
        ))}
      </div>

      <div className="mx-auto w-full max-w-[1400px] px-[max(3vw,16px)]">
        <div className="mt-7 flex flex-wrap items-center gap-y-3 rounded-[14px] bg-base-200 px-5 py-[18px] ring-1 ring-base-content/10 max-[600px]:flex-col max-[600px]:items-stretch">
          {STAGES.map((stage, index) => (
            <div key={stage.label} className="contents">
              {index > 0 && (
                <span
                  aria-hidden="true"
                  className="mx-1.5 hidden min-w-6 max-w-[90px] flex-[1_1_24px] border-t-[1.5px] border-dashed border-base-content/25 min-[601px]:block"
                />
              )}
              <div
                aria-current={stage.open ? 'step' : undefined}
                className={`flex flex-col gap-0.5 rounded-[10px] px-3 py-1.5 ${stage.open ? 'bg-primary/10' : 'opacity-70'}`}
              >
                <span className="font-mono text-[11px] font-medium uppercase tracking-[0.06em] text-primary">
                  {stage.label}
                </span>
                <b className="text-[15px] font-semibold">{stage.name}</b>
                <small className={`text-[12.5px] ${stage.open ? 'text-base-content/80' : 'text-subtle'}`}>
                  {stage.note}
                </small>
              </div>
            </div>
          ))}
          <div className="ml-auto flex items-center gap-1.5 text-[13px] text-subtle max-[900px]:ml-0 max-[900px]:w-full max-[900px]:pt-2">
            <span>Solve in</span>
            {LANGUAGES.map((language) => (
              <span
                key={language.name}
                className={`inline-flex h-[26px] items-center rounded-full px-2.5 text-[13px] ${
                  language.available
                    ? 'bg-primary/10 text-base-content ring-1 ring-primary'
                    : 'text-muted opacity-55 ring-1 ring-base-content/15'
                }`}
              >
                {language.name}
              </span>
            ))}
            <em className="text-xs not-italic">later</em>
          </div>
        </div>
      </div>
    </section>
  )
}
