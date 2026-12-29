import { LandingPage } from '../pages/LandingPage'
import { PublicLayout } from './PublicLayout'

/** The page that stays blurred behind the sign in and create account window (prototype: the landing page). */
export function AuthBackground() {
  return (
    <PublicLayout>
      <LandingPage />
    </PublicLayout>
  )
}
