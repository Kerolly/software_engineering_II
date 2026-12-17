import { AuthScreen } from '../components/AuthScreen'
import { SignInForm } from '../components/AuthForms'

export function SignInPage() {
  return (
    <AuthScreen mode="sign-in" title="Welcome back" subtitle="Pick up where you left off.">
      <SignInForm />
    </AuthScreen>
  )
}
