import { Navigate, Route, Routes } from 'react-router-dom'
import { RequireAdmin } from './auth/RequireAdmin'
import { RequireAuth } from './auth/RequireAuth'
import { AdminLayout } from './components/AdminLayout'
import { Layout } from './components/Layout'
import { PublicLayout } from './components/PublicLayout'
import { AdminSettingsPage } from './pages/admin/AdminSettingsPage'
import { CreateAccountPage } from './pages/CreateAccountPage'
import { TestsPage } from './pages/dev/TestsPage'
import { MissionControlPage } from './missions/MissionControlPage'
import { LandingPage } from './pages/LandingPage'
import { SignInPage } from './pages/SignInPage'
import {
  AdminPlaceholderPage,
  LeaderboardPage,
  NotFoundPage,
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
          <Route path="/problems" element={<MissionControlPage />} />
          <Route path="/problems/:slug" element={<ProblemWorkspacePage />} />
          <Route path="/leaderboard" element={<LeaderboardPage />} />
          <Route path="/profile" element={<ProfilePage />} />
        </Route>
        {import.meta.env.DEV && <Route path="/tests" element={<TestsPage />} />}
        <Route path="*" element={<NotFoundPage />} />
      </Route>
      <Route element={<Layout wide />}>
        <Route element={<RequireAuth />}>
          <Route element={<RequireAdmin />}>
            <Route path="/admin" element={<AdminLayout />}>
              {/* Settings is the only finished page; Problems becomes the first one when it exists. */}
              <Route index element={<Navigate to="settings" replace />} />
              <Route path="problems" element={<AdminPlaceholderPage title="Problems" />} />
              <Route path="curriculum" element={<AdminPlaceholderPage title="Curriculum" />} />
              <Route path="users" element={<AdminPlaceholderPage title="Users" />} />
              <Route path="settings" element={<AdminSettingsPage />} />
            </Route>
          </Route>
        </Route>
      </Route>
    </Routes>
  )
}

export default AppRoutes