import { Navigate, Route, Routes } from 'react-router-dom'
import { RequireAdmin } from './auth/RequireAdmin'
import { RequireAuth } from './auth/RequireAuth'
import { AdminLayout } from './components/AdminLayout'
import { Layout } from './components/Layout'
import { PublicLayout } from './components/PublicLayout'
import { AdminCurriculumPage } from './pages/admin/AdminCurriculumPage'
import { AdminProblemEditorPage } from './pages/admin/AdminProblemEditorPage'
import { AdminProblemsPage } from './pages/admin/AdminProblemsPage'
import { AdminSettingsPage } from './pages/admin/AdminSettingsPage'
import { AdminUsersPage } from './pages/admin/AdminUsersPage'
import { CreateAccountPage } from './pages/CreateAccountPage'
import { TestsPage } from './pages/dev/TestsPage'
import { MissionControlPage } from './missions/MissionControlPage'
import { LandingPage } from './pages/LandingPage'
import { SignInPage } from './pages/SignInPage'
import {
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
              <Route index element={<Navigate to="problems" replace />} />
              <Route path="problems" element={<AdminProblemsPage />} />
              <Route path="problems/:id" element={<AdminProblemEditorPage />} />
              <Route path="curriculum" element={<AdminCurriculumPage />} />
              <Route path="users" element={<AdminUsersPage />} />
              <Route path="settings" element={<AdminSettingsPage />} />
            </Route>
          </Route>
        </Route>
      </Route>
    </Routes>
  )
}

export default AppRoutes