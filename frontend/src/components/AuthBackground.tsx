import { HomePage } from '../pages/PlaceholderPages'

/**
 * The page that stays blurred behind the sign in and create account window (prototype: the landing page).
 * For now it is the placeholder home page. When the landing page is in main, return it here instead:
 * this is the only place to change.
 */
export function AuthBackground() {
  return <HomePage />
}
