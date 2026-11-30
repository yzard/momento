import { useEffect, useId, useRef, type ReactNode } from 'react'
import { X } from 'lucide-react'
import { useFocusTrap } from '../../hooks/useFocusTrap'
import { cn } from '../../lib/utils'
import Button from './Button'
import GlassSurface from './GlassSurface'

export interface DialogProps {
  open?: boolean
  onClose: () => void
  closeDisabled?: boolean
  role?: 'dialog' | 'alertdialog'
  title: string
  subtitle?: string | null
  description?: string | null
  showCloseButton?: boolean
  closeLabel?: string
  children?: ReactNode
  footer?: ReactNode
  className?: string
}

export default function Dialog({
  open = true,
  onClose,
  closeDisabled = false,
  role = 'dialog',
  title,
  subtitle = null,
  description = null,
  showCloseButton = false,
  closeLabel = 'Close dialog',
  children,
  footer,
  className,
}: DialogProps) {
  const titleId = useId()
  const descriptionId = useId()
  const panelRef = useRef<HTMLDivElement>(null)

  useFocusTrap(panelRef, open)

  useEffect(() => {
    if (!open) return
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape' || closeDisabled) return
      event.preventDefault()
      onClose()
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [closeDisabled, onClose, open])

  if (!open) return null

  return (
    <div
      className="fixed inset-0 z-dialog flex items-end justify-center bg-[hsl(0_0%_0%/var(--scrim-modal-alpha))] sm:items-center sm:p-4"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !closeDisabled) onClose()
      }}
    >
      <GlassSurface
        ref={panelRef}
        material="thick"
        role={role}
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={description ? descriptionId : undefined}
        tabIndex={-1}
        className={cn(
          'w-full max-w-full overflow-hidden rounded-t-xl p-5 shadow-float outline-none animate-slide-in motion-reduce:animate-fade-in sm:max-w-[420px] sm:rounded-lg sm:p-6',
          className
        )}
        onClick={(event) => event.stopPropagation()}
      >
        <div
          className="mx-auto mb-3 h-[5px] w-9 rounded-full bg-[hsl(var(--separator)/0.3)] sm:hidden"
          aria-hidden="true"
        />
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <h2 id={titleId} className="text-headline glass-foreground">
              {title}
            </h2>
            {subtitle ? <p className="mt-0.5 text-footnote glass-secondary">{subtitle}</p> : null}
          </div>
          {showCloseButton ? (
            <Button
              variant="plain"
              size="icon"
              onClick={onClose}
              disabled={closeDisabled}
              aria-label={closeLabel}
              className="-mr-2 -mt-2"
            >
              <X className="h-5 w-5" aria-hidden="true" />
            </Button>
          ) : null}
        </div>
        {description ? (
          <p id={descriptionId} className="mt-2 text-callout text-muted-foreground">
            {description}
          </p>
        ) : null}
        {children ? <div className="mt-4">{children}</div> : null}
        {footer ? <div className="mt-6 flex justify-end gap-2">{footer}</div> : null}
      </GlassSurface>
    </div>
  )
}
