import { NavLink, useNavigate } from 'react-router-dom'
import type { MeResponse } from '../api/generated/client/model'
import { useAuth } from '../auth/AuthContext'

interface AccountMenuProps {
  /** Missing while it loads or when our API cannot be reached. */
  me?: MeResponse
  /** The links of the header. On a phone the header has no room for them, so they are shown here. */
  pages: { to: string; label: string }[]
}

/** The avatar and its menu. It is a native popover, so a click outside or Esc closes it. */
export function AccountMenu({ me, pages }: AccountMenuProps) {
  const { user, signOut } = useAuth()
  const navigate = useNavigate()
  const name = me?.displayName ?? user?.displayName ?? user?.email ?? 'Account'

  const leave = () => {
    // First to a public page: signing out on a protected one would keep it as the page to return to.
    navigate('/')
    void signOut()
  }

  return (
    <>
      <button
        type="button"
        popoverTarget="account-menu"
        aria-label="Account menu"
        style={{ anchorName: '--account-menu' }}
        className="grid size-[34px] cursor-pointer place-items-center rounded-full bg-primary text-sm font-semibold text-primary-content transition-shadow hover:ring-4 hover:ring-base-300"
      >
        {name.charAt(0).toUpperCase()}
      </button>

      <div
        popover="auto"
        id="account-menu"
        style={{ positionAnchor: '--account-menu' }}
        onClick={(event) => {
          if ((event.target as Element).closest('a, button')) event.currentTarget.hidePopover()
        }}
        className="dropdown dropdown-end mt-2.5 w-[260px] rounded-[10px] border border-line-strong bg-base-200 p-1.5 text-sm text-base-content shadow-2xl"
      >
        <div className="mb-1.5 border-b border-line px-3 pb-3 pt-2.5">
          <b className="block truncate text-[15px] font-semibold">{name}</b>
          <span className="text-[13px] text-muted">
            {me?.role === 'ADMIN' ? 'Administrator' : me ? `Level ${me.level} · ${me.xp} Stardust` : user?.email}
          </span>
        </div>
        <nav aria-label="Account">
          {pages.map((page) => (
            <NavLink
              key={page.to}
              to={page.to}
              className={({ isActive }) =>
                `flex h-10 items-center rounded-md px-3 hover:bg-base-300 ${isActive ? 'bg-base-300' : ''} ${
                  page.to === '/profile' ? '' : 'md:hidden'
                }`
              }
            >
              {page.label}
            </NavLink>
          ))}
        </nav>
        <button
          type="button"
          onClick={leave}
          className="mt-1.5 flex h-10 w-full cursor-pointer items-center rounded-md px-3 hover:bg-base-300"
        >
          Sign out
        </button>
      </div>
    </>
  )
}
