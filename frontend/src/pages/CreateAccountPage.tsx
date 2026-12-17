import { AuthScreen } from '../components/AuthScreen'
import { SignUpForm } from '../components/AuthForms'

export function CreateAccountPage() {
  return (
    <AuthScreen mode="sign-up" title="Start your first mission" subtitle="A free account. No credit card.">
      <SignUpForm />
    </AuthScreen>
  )
}
