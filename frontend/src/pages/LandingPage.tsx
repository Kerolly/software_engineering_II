import { FinalCta } from '../components/landing/FinalCta'
import { Hero } from '../components/landing/Hero'
import { HowItWorks } from '../components/landing/HowItWorks'
import { MissionDemo } from '../components/landing/MissionDemo'
import { Momentum } from '../components/landing/Momentum'
import { Ranks } from '../components/landing/Ranks'
import { Sectors } from '../components/landing/Sectors'

/** The page a visitor sees at "/". Sections are added here in the order of the prototype. */
export function LandingPage() {
  return (
    <>
      <Hero />
      <MissionDemo />
      <HowItWorks />
      <Sectors />
      <Ranks />
      <Momentum />
      <FinalCta />
    </>
  )
}
