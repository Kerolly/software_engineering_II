import { Link, useParams } from 'react-router-dom'

interface PageShellProps {
  title: string
  description: string
  children?: React.ReactNode
}

function PlaceholderShell({ title, description, children }: PageShellProps) {
  return (
    <section className="space-y-4">
      <h1 className="text-3xl font-bold">{title}</h1>
      <p className="text-base-content/75">{description}</p>
      {children}
    </section>
  )
}

export function HomePage() {
  return (
    <PlaceholderShell
      title="Welcome to Kodeling"
      description="Learn Python step by step through guided space missions, instant browser feedback, and daily streaks."
    >
      <div className="flex flex-wrap gap-3 pt-2">
        <Link to="/problems" className="btn btn-primary">
          Explore Missions
        </Link>
        <Link to="/login" className="btn btn-outline">
          Sign in
        </Link>
      </div>
    </PlaceholderShell>
  )
}

export function LoginPage() {
  return (
    <PlaceholderShell
      title="Sign in"
      description="Firebase authentication placeholder. Users will sign in or create an account here."
    />
  )
}

export function RegisterPage() {
  return (
    <PlaceholderShell
      title="Create account"
      description="Firebase authentication placeholder. Users will create an account here."
    />
  )
}

export function ProblemsPage() {
  return (
    <PlaceholderShell
      title="Missions"
      description="Problem catalog placeholder grouped by topic (variables, loops, strings, lists, dictionaries, functions)."
    >
      <div className="pt-2">
        <Link to="/problems/two-sum" className="btn btn-sm btn-secondary">
          Open sample mission (two-sum)
        </Link>
      </div>
    </PlaceholderShell>
  )
}

export function ProblemWorkspacePage() {
  const { slug } = useParams<{ slug: string }>()

  return (
    <PlaceholderShell
      title={`Mission: ${slug ?? 'unknown'}`}
      description="Problem statement, CodeMirror editor, in-browser Run, and Submit results placeholder."
    />
  )
}

export function ProfilePage() {
  return (
    <PlaceholderShell
      title="Cadet Profile"
      description="XP, rank, daily streak, star-map activity grid, and earned badges placeholder."
    />
  )
}

export function AdminPage() {
  return (
    <PlaceholderShell
      title="Admin Control"
      description="Admin panel placeholder for managing problems, hints, users, settings, and audit logs."
    />
  )
}

export function NotFoundPage() {
  return (
    <PlaceholderShell
      title="404 — Page not found"
      description="The coordinates you entered do not match any sector in Kodeling."
    >
      <div className="pt-2">
        <Link to="/" className="btn btn-primary">
          Return Home
        </Link>
      </div>
    </PlaceholderShell>
  )
}