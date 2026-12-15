import { Hero } from '../components/landing/Hero'
import { MissionDemo } from '../components/landing/MissionDemo'

/** The page a visitor sees at "/". Sections are added here in the order of the prototype. */
export function LandingPage() {
  return (
    <>
      <Hero />
      <MissionDemo />
    </>
  )
}
