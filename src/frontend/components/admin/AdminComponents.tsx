import { useId, type ReactNode } from 'react'
import type { LucideIcon } from 'lucide-react'

import { cn } from '../../lib/utils'

export interface AdminMetric {
  label: string
  value: number | string | null
  emphasis?: boolean
}

export function AdminPanel({
  icon: Icon,
  title,
  description,
  children,
}: {
  icon: LucideIcon
  title: string
  description: string
  children: ReactNode
}) {
  return (
    <section className="hairline overflow-hidden rounded-md bg-card">
      <div className="hairline-b flex items-center gap-3.5 px-5 py-4 sm:px-6 sm:py-5">
        <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-sm bg-secondary text-foreground">
          <Icon aria-hidden="true" className="h-4 w-4" />
        </div>
        <div>
          <h2 className="text-headline text-foreground">{title}</h2>
          <p className="mt-0.5 text-callout text-muted-foreground">{description}</p>
        </div>
      </div>
      <div className="p-5 sm:p-6">{children}</div>
    </section>
  )
}

export function AdminStatusMetrics({ metrics }: { metrics: readonly AdminMetric[] }) {
  return (
    <dl className="grid grid-cols-2 gap-3 text-callout sm:grid-cols-4" aria-live="polite">
      {metrics.map((metric) => (
        <div key={metric.label} className="hairline rounded-sm bg-muted/40 p-3">
          <dt className="mb-1 text-footnote font-semibold text-muted-foreground">{metric.label}</dt>
          <dd
            className={cn(
              'font-mono text-title3 tabular-nums text-foreground',
              metric.emphasis && 'text-destructive'
            )}
          >
            {metric.value ?? '—'}
          </dd>
        </div>
      ))}
    </dl>
  )
}

export function AdminFailureLog({ title, entries }: { title: string; entries: readonly string[] }) {
  const inputId = useId()
  const value = entries.length > 0 ? entries.join('\n') : 'No failures.'

  return (
    <div className="mt-6">
      <label
        htmlFor={inputId}
        className="mb-2 block text-footnote font-semibold text-muted-foreground"
      >
        {title}
      </label>
      <textarea
        id={inputId}
        aria-label={title}
        value={value}
        readOnly
        spellCheck={false}
        className="hairline min-h-32 w-full resize-y select-text rounded-md bg-muted/30 p-3.5 font-mono text-caption leading-5 text-foreground outline-none focus-visible:ring-2 focus-visible:ring-ring"
      />
    </div>
  )
}
