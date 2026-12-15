import { Link } from 'react-router-dom'
import planetLoops from '../../assets/planets/planet-loops.svg'
import planetStrings from '../../assets/planets/planet-strings.svg'

/** Top of the landing page: the promise, the two main buttons, and the planet system. */
export function Hero() {
  return (
    <section className="relative overflow-hidden">
      {/* Decoration only. On phones the planet sits faded behind the text so it never hides the words. */}
      <div aria-hidden="true" className="pointer-events-none absolute inset-0">
        <img
          src={planetLoops}
          alt=""
          className="absolute -right-32 top-4 w-[380px] opacity-30 md:-right-16 md:top-0 md:w-[600px] md:opacity-100"
        />
        <img
          src={planetStrings}
          alt=""
          className="absolute right-[44%] top-8 hidden w-16 md:block lg:right-[40%] lg:w-20"
        />
        <span className="absolute bottom-10 right-[30%] hidden size-7 rounded-full bg-gradient-to-br from-base-content/60 to-base-300 md:block" />
      </div>

      <div className="relative mx-auto w-full max-w-6xl px-4 pb-16 pt-14 md:pb-28 md:pt-24">
        <h1 className="max-w-[11ch] text-[42px] font-semibold leading-[1.02] tracking-[-0.045em] md:text-[80px]">
          Learn Python one mission at a time.
        </h1>
        <p className="mt-6 max-w-xl text-base leading-[1.55] text-base-content/70 md:text-lg">
          Short, focused missions with instant feedback. Your code runs right in the browser, every test tells you
          exactly what happened, and a daily streak keeps you coming back.
        </p>

        <div className="mt-8 flex flex-col gap-3 sm:flex-row">
          <Link to="/register" className="btn btn-primary btn-lg">
            Start for free
          </Link>
          <Link to="/problems" className="btn btn-lg">
            Browse missions
          </Link>
        </div>

        <p className="mt-5 text-sm text-base-content/60">25 missions across 6 sectors · No credit card</p>
      </div>
    </section>
  )
}
