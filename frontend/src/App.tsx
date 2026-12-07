import { Route, Routes } from 'react-router-dom'
import { Layout } from './components/Layout'
import {
  AdminPage,
  HomePage,
  LoginPage,
  NotFoundPage,
  ProblemsPage,
  ProblemWorkspacePage,
  ProfilePage,
} from './pages/PlaceholderPages'

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route path="/" element={<HomePage />} />
        <Route path="/login" element={<LoginPage />} />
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