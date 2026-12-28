import { Route, Routes } from 'react-router-dom'
import { Layout } from './components/Layout'
import { PublicLayout } from './components/PublicLayout'
import { LandingPage } from './pages/LandingPage'
import {
  AdminPage,
  LoginPage,
  NotFoundPage,
  ProblemsPage,
  ProblemWorkspacePage,
  ProfilePage,
  RegisterPage,
} from './pages/PlaceholderPages'

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<PublicLayout />}>
        <Route path="/" element={<LandingPage />} />
      </Route>
      <Route element={<Layout />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/problems" element={<ProblemsPage />} />
        <Route path="/problems/:slug" element={<ProblemWorkspacePage />} />
        <Route path="/profile" element={<ProfilePage />} />
        <Route path="/admin" element={<AdminPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}

export default AppRoutes