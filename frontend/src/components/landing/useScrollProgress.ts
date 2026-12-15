import { useEffect, useState, type RefObject } from 'react'
import { clamp } from './storyProgress'

/** At this width or below the section is not "sticky": it is a normal block that scrolls past. */
export const NARROW_MAX_WIDTH = 900

/**
 * How far the user has scrolled through a section, from 0 (not reached) to 1 (passed).
 * Wide screens: the section is tall and its content sticks, so progress follows the scroll inside it.
 * Narrow screens: progress follows the section crossing the viewport.
 */
export function sectionProgress(rect: { top: number; height: number }, viewportHeight: number, viewportWidth: number) {
  if (viewportWidth <= NARROW_MAX_WIDTH) {
    return clamp((viewportHeight * 0.7 - rect.top) / (rect.height + viewportHeight * 0.2), 0, 1)
  }
  return clamp(-rect.top / Math.max(rect.height - viewportHeight, 1), 0, 1)
}

/** Follows the scroll position and returns the progress through the element. Pass `enabled = false` to skip it. */
export function useScrollProgress(ref: RefObject<HTMLElement | null>, enabled = true) {
  const [progress, setProgress] = useState(0)

  useEffect(() => {
    const element = ref.current
    if (!enabled || !element) return

    let frame = 0
    const update = () => {
      frame = 0
      setProgress(sectionProgress(element.getBoundingClientRect(), window.innerHeight, window.innerWidth))
    }
    // One update per animation frame, however many scroll events arrive.
    const schedule = () => {
      if (!frame) frame = window.requestAnimationFrame(update)
    }

    update()
    window.addEventListener('scroll', schedule, { passive: true })
    window.addEventListener('resize', schedule)
    return () => {
      window.removeEventListener('scroll', schedule)
      window.removeEventListener('resize', schedule)
      if (frame) window.cancelAnimationFrame(frame)
    }
  }, [ref, enabled])

  return progress
}
