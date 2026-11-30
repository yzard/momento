import type { ReactNode } from 'react'
import { Loader2 } from 'lucide-react'
import { cn } from '../../lib/utils'

export type PageStateKind = 'empty' | 'loading' | 'error'

export interface PageStateProps {
  kind: PageStateKind
  icon?: ReactNode
  title: string
  description: string | null
  action?: ReactNode | null
  className?: string
}

export default function PageState({
  kind,
  icon,
  title,
  description,
  action = null,
  className,
}: PageStateProps) {
  if (kind === 'loading') {
    return (
      <div
        className={cn(
          'flex min-h-[320px] flex-col items-center justify-center gap-4 px-6 py-16 text-center',
          className
        )}
      >
        <Loader2 className="h-10 w-10 animate-spin text-muted-foreground" aria-hidden="true" />
        <p className="max-w-[36ch] text-callout text-muted-foreground" aria-live="polite">
          {description ?? title}
        </p>
      </div>
    )
  }

  return (
    <div
      className={cn(
        'flex min-h-[320px] flex-col items-center justify-center px-6 py-16 text-center',
        className
      )}
    >
      {icon ? (
        <div
          className={cn(
            'mb-4 flex h-10 w-10 items-center justify-center [&>svg]:h-10 [&>svg]:w-10',
            kind === 'error' ? 'text-destructive' : 'text-muted-foreground'
          )}
          aria-hidden="true"
        >
          {icon}
        </div>
      ) : null}
      <h2 className="text-title3 text-foreground">{title}</h2>
      {description ? (
        <p className="mt-2 max-w-[36ch] text-callout text-muted-foreground">{description}</p>
      ) : null}
      {action ? <div className="mt-6">{action}</div> : null}
    </div>
  )
}
