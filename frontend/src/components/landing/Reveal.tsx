import { useEffect, useRef, useState, type CSSProperties, type ElementType, type ReactNode } from 'react'
import './reveal.css'

interface RevealProps {
  /** The tag to render; a div by default. */
  as?: ElementType
  /** Delay in steps of 70ms, so the pieces of one block come in one after the other. */
  delay?: number
  className?: string
  children: ReactNode
}

/** Wraps a piece of the page so that it fades up the first time it scrolls into view. */
export function Reveal({ as: Tag = 'div', delay = 0, className = '', children }: RevealProps) {
  const ref = useRef<HTMLElement>(null)
  // Without IntersectionObserver (old browsers, tests) there is nothing to wait for: show it.
  const [shown, setShown] = useState(typeof IntersectionObserver === 'undefined')

  useEffect(() => {
    const element = ref.current
    if (!element || shown) return
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) {
          setShown(true)
          observer.disconnect()
        }
      },
      { threshold: 0.12, rootMargin: '0px 0px -5% 0px' },
    )
    observer.observe(element)
    return () => observer.disconnect()
  }, [shown])

  return (
    <Tag
      ref={ref}
      className={`reveal ${shown ? 'is-in' : ''} ${className}`.trim()}
      style={{ '--d': delay } as CSSProperties}
    >
      {children}
    </Tag>
  )
}
