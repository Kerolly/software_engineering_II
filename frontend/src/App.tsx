import { Route, Routes } from 'react-router-dom'
import { RequireAuth } from './auth/RequireAuth'
import { Layout } from './components/Layout'
import { PublicLayout } from './components/PublicLayout'
import { CreateAccountPage } from './pages/CreateAccountPage'
import { LandingPage } from './pages/LandingPage'
import { SignInPage } from './pages/SignInPage'
import {
  AdminPage,
  LeaderboardPage,
  NotFoundPage,
  ProblemsPage,
  ProblemWorkspacePage,
  ProfilePage,
} from './pages/PlaceholderPages'

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<PublicLayout />}>
        <Route path="/" element={<LandingPage />} />
      </Route>
      <Route path="/login" element={<SignInPage />} />
      <Route path="/register" element={<CreateAccountPage />} />
      <Route element={<Layout />}>
        <Route element={<RequireAuth />}>
          <Route path="/problems" element={<ProblemsPage />} />
          <Route path="/problems/:slug" element={<ProblemWorkspacePage />} />
          <Route path="/leaderboard" element={<LeaderboardPage />} />
          <Route path="/profile" element={<ProfilePage />} />
          <Route path="/admin" element={<AdminPage />} />
        </Route>
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}

export default AppRoutes