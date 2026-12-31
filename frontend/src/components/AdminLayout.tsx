import { useQuery } from '@tanstack/react-query'
import { NavLink, Outlet } from 'react-router-dom'
import { getAdminProblemCounts, getAdminUserSummary } from '../api/mock/adminApi'
import { ADMIN_KEY } from './admin/adminQueries'
import { DocIcon, OrbitIcon, SlidersIcon, UsersIcon } from './landing/icons'

const SECTIONS = [
  {
    title: 'Content',
    links: [
      { to: '/admin/problems', label: 'Problems', Icon: DocIcon },
      { to: '/admin/curriculum', label: 'Curriculum', Icon: OrbitIcon },
      { to: '/admin/users', label: 'Users', Icon: UsersIcon },
    ],
  },
  { title: 'Platform', links: [{ to: '/admin/settings', label: 'Settings', Icon: SlidersIcon }] },
]

/** The admin area: its own menu on the left (a scrolling row on phones) and the page. */
export function AdminLayout() {
  const { data: problems } = useQuery({ queryKey: [ADMIN_KEY, 'problem-counts'], queryFn: getAdminProblemCounts })
  const { data: users } = useQuery({ queryKey: [ADMIN_KEY, 'user-summary'], queryFn: getAdminUserSummary })
  const counts: Record<string, number | undefined> = { '/admin/problems': problems?.all, '/admin/users': users?.accounts }

  return (
    <div className="grid flex-1 grid-rows-[auto_1fr] md:grid-cols-[200px_minmax(0,1fr)] md:grid-rows-1 lg:grid-cols-[240px_minmax(0,1fr)]">
      <nav
        aria-label="Admin"
        className="sticky top-16 z-10 flex gap-0.5 overflow-x-auto [scrollbar-width:none] border-b border-line bg-base-100 px-3 py-2.5 md:h-[calc(100vh-64px)] md:flex-col md:border-b-0 md:border-r md:bg-well md:py-5"
      >
        {SECTIONS.map((section) => (
          <div key={section.title} className="flex shrink-0 gap-0.5 md:mb-5 md:flex-col">
            <h2 className="mb-2 px-3 text-[13px] font-semibold text-subtle max-md:hidden">{section.title}</h2>
            {section.links.map(({ to, label, Icon }) => (
              <NavLink
                key={to}
                to={to}
                className="flex h-10 items-center gap-3 rounded-lg border border-transparent px-3 text-[15px] hover:bg-base-300 aria-[current=page]:border-line aria-[current=page]:bg-base-200"
              >
                <Icon className="size-[18px] text-primary" />
                {label}
                {counts[to] !== undefined && (
                  <span aria-hidden="true" className="ml-auto text-[13px] tabular-nums text-subtle max-md:hidden">
                    {counts[to]}
                  </span>
                )}
              </NavLink>
            ))}
          </div>
        ))}
      </nav>
      <div className="min-w-0 px-[clamp(16px,3vw,40px)] pb-28 pt-8">
        <Outlet />
      </div>
    </div>
  )
}
