import type { ReactNode } from 'react'

import GlassSurface from '../ui/GlassSurface'
import { cn } from '../../lib/utils'

interface PageFrameProps {
  children: ReactNode
  className?: string
}

export function PageFrame({ children, className }: PageFrameProps) {
  return (
    <div
      data-page-frame="true"
      className={cn('w-full px-4 pb-20 sm:px-6 md:px-8 xl:px-10', className)}
    >
      {children}
    </div>
  )
}

export function PageTitleBar({ children, className }: PageFrameProps) {
  return (
    <GlassSurface
      as="header"
      material="header"
      className={cn(
        'sticky top-0 z-sticky -mx-4 px-4 pb-6 pt-16 sm:-mx-6 sm:px-6 md:-mx-8 md:px-8 md:pt-6 xl:-mx-10 xl:px-10',
        className
      )}
    >
      {children}
    </GlassSurface>
  )
}

interface PageHeaderProps {
  title: string
  description: string | null
  actions: ReactNode | null
}

export function PageHeader({ title, description, actions }: PageHeaderProps) {
  return (
    <PageTitleBar className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
      <div className="min-w-0">
        <h1 className="text-title text-foreground md:text-large-title">{title}</h1>
        {description && <p className="mt-1 text-callout text-muted-foreground">{description}</p>}
      </div>
      {actions && <div className="w-full shrink-0 lg:ml-auto lg:w-auto">{actions}</div>}
    </PageTitleBar>
  )
}
