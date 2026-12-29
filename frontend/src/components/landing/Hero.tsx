import { Link } from 'react-router-dom'
import planetFunctions from '../../assets/planets/planet-functions.svg'
import planetLoops from '../../assets/planets/planet-loops.svg'
import planetStrings from '../../assets/planets/planet-strings.svg'
import { useLanguage } from '../../i18n/languageContext'
import { Reveal } from './Reveal'
import './hero.css'

/** Top of the landing page: the promise, the two main buttons, and the planet system. */
export function Hero() {
  const { t } = useLanguage()

  return (
    <section className="hero-sky relative isolate overflow-x-clip">
      <div className="relative mx-auto w-full max-w-[1400px] px-[max(3vw,16px)] pt-[clamp(64px,10vw,120px)]">
        {/* Decoration only (see hero.css): two orbit rings, the planet, two moons and a satellite. */}
        <div aria-hidden="true" className="hero-orbit">
          <span className="hero-orbit__ring hero-orbit__ring--inner" />
          <span className="hero-orbit__ring hero-orbit__ring--outer" />
          <img src={planetLoops} alt="" className="hero-orbit__planet" />
          <img src={planetStrings} alt="" className="hero-orbit__moon hero-orbit__moon--violet" />
          <img src={planetFunctions} alt="" className="hero-orbit__moon hero-orbit__moon--ice" />
          <span className="hero-orbit__satellite" />
        </div>

        {/* 8.2em keeps "Learn Python one" and "mission at a time." on two lines, whichever font is used. */}
        <Reveal
          as="h1"
          className="max-w-[8.2em] text-[clamp(42px,6.6vw,80px)] font-semibold leading-[1.02] tracking-[-0.045em]"
        >
          {t('Learn Python one mission at a time.')}
        </Reveal>
        <Reveal as="p" delay={1} className="mt-6 max-w-[560px] text-[clamp(18px,1.9vw,20px)] leading-[1.55] text-muted">
          {t(
            'Short, focused missions with instant feedback. Your code runs right in the browser, every test tells you exactly what happened, and a daily streak keeps you coming back.',
          )}
        </Reveal>

        <Reveal delay={2} className="mt-9 flex flex-col gap-3 sm:flex-row">
          <Link to="/register" className="btn btn-primary h-11 min-h-11 rounded-[10px] px-[22px] text-[15px] font-semibold">
            {t('Start for free')}
          </Link>
          <Link
            to="/problems"
            className="btn h-11 min-h-11 rounded-[10px] border-0 bg-base-content/[0.07] px-[22px] text-[15px] font-semibold"
          >
            {t('Browse missions')}
          </Link>
        </Reveal>

        <Reveal as="p" delay={3} className="mt-[18px] text-sm text-subtle">
          {t('25 missions across 6 sectors · No credit card')}
        </Reveal>
      </div>
    </section>
  )
}
