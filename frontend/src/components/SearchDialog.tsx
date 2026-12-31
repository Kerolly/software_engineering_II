import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { SearchIcon } from './landing/icons'

const SHORTCUT = /Mac|iPhone|iPad/.test(navigator.userAgent) ? '⌘ K' : 'Ctrl K'

/** The Search button of the header and its window (also opened with Ctrl K or ⌘ K). It jumps to a page by name. */
export function SearchDialog({ pages }: { pages: { to: string; label: string }[] }) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const [text, setText] = useState('')
  const navigate = useNavigate()
  const results = pages.filter((page) => page.label.toLowerCase().includes(text.trim().toLowerCase()))

  const open = () => {
    if (dialogRef.current?.open) return
    setText('')
    dialogRef.current?.showModal()
  }
  const close = () => dialogRef.current?.close()

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault()
        open()
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [])

  const openFirst = (event: FormEvent) => {
    event.preventDefault()
    if (results.length === 0) return
    navigate(results[0].to)
    close()
  }

  return (
    <>
      <button
        type="button"
        onClick={open}
        aria-label={`Search (${SHORTCUT})`}
        className="mr-1 flex h-[34px] cursor-pointer items-center gap-2 rounded-lg border border-line bg-well px-2.5 text-[13.5px] text-subtle transition-colors hover:border-line-strong hover:text-muted min-[1101px]:min-w-[180px]"
      >
        <SearchIcon />
        <span className="max-[1100px]:hidden">Search</span>
        <kbd className="ml-auto rounded-[5px] border border-line-strong px-1.5 font-mono text-[11.5px] max-[1100px]:hidden">
          {SHORTCUT}
        </kbd>
      </button>

      <dialog
        ref={dialogRef}
        aria-label="Search"
        onClick={(event) => {
          // A click on the dialog element itself is a click on the backdrop: the content covers the rest.
          if (event.target === event.currentTarget) close()
        }}
        className="mx-auto mt-[12vh] w-[min(620px,calc(100%-32px))] rounded-box border border-line-strong bg-base-200 text-base-content shadow-2xl backdrop:bg-black/50"
      >
        <form onSubmit={openFirst}>
          <label className="flex h-14 items-center gap-3 border-b border-line px-4 text-subtle">
            <SearchIcon />
            <input
              autoFocus
              value={text}
              onChange={(event) => setText(event.target.value)}
              aria-label="Search pages"
              placeholder="Search pages"
              className="flex-1 text-base text-base-content outline-hidden placeholder:text-subtle"
            />
          </label>
          <ul className="p-1.5">
            {results.map((page) => (
              <li key={page.to}>
                <Link
                  to={page.to}
                  onClick={close}
                  className="block rounded-lg px-2.5 py-2.5 text-sm font-medium hover:bg-base-300 focus-visible:bg-base-300"
                >
                  {page.label}
                </Link>
              </li>
            ))}
            {results.length === 0 && <li className="p-6 text-center text-sm text-subtle">No page with this name.</li>}
          </ul>
        </form>
      </dialog>
    </>
  )
}
