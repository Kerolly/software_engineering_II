/** The small blue and yellow "Py" square that stands for Python (prototype: `.py-dot`). */
export function PythonBadge() {
  return (
    <span
      aria-hidden="true"
      className="relative inline-grid size-4 flex-none place-items-center rounded-[4px] bg-[linear-gradient(135deg,#3776ab_50%,#f7c93e_50%)] text-[8.5px] font-bold leading-none tracking-[-0.02em] text-white shadow-[inset_0_0_0_1px_rgba(255,255,255,0.18)] [text-shadow:0_1px_1px_rgba(0,0,0,0.35)]"
    >
      Py
    </span>
  )
}
