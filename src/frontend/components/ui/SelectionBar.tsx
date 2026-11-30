import type { ReactNode } from 'react'
import { CheckSquare2, X } from 'lucide-react'
import { cn } from '../../lib/utils'
import Button from './Button'
import GlassSurface from './GlassSurface'

export interface SelectionAction {
  label: string
  icon: ReactNode
  onClick: () => void
  destructive?: boolean
  disabled?: boolean
}

export interface SelectionBarProps {
  selectedCount: number
  isProcessing: boolean
  actions: SelectionAction[]
  onClear: (() => void) | null
  onDone: (() => void) | null
  leadingContent?: ReactNode
  className?: string
}

export function MediaSelectButton({
  onClick,
  className,
}: {
  onClick: () => void
  className?: string
}) {
  return (
    <Button
      variant="glass"
      icon={<CheckSquare2 className="h-4 w-4" />}
      onClick={onClick}
      className={className}
    >
      Select
    </Button>
  )
}

export default function SelectionBar({
  selectedCount,
  isProcessing,
  actions,
  onClear,
  onDone,
  leadingContent,
  className,
}: SelectionBarProps) {
  const hasSelection = selectedCount > 0

  return (
    <GlassSurface
      material="chrome"
      role="toolbar"
      aria-label="Media selection"
      className={cn(
        'fixed bottom-[calc(1rem+env(safe-area-inset-bottom))] left-1/2 z-dock flex w-[calc(100%-2rem)] max-w-[720px] -translate-x-1/2 items-center justify-between gap-2 rounded-full px-3 py-2 shadow-float animate-dock-in motion-reduce:animate-fade-in sm:rounded-lg sm:px-4',
        className
      )}
    >
      <div className="flex min-w-0 items-center gap-3 pl-1">
        <p className="shrink-0 text-headline tabular-nums glass-foreground">
          {selectedCount} selected
        </p>
        {leadingContent}
      </div>

      <div className="flex min-w-0 items-center gap-1 overflow-x-auto">
        {actions.map((action) => (
          <Button
            key={action.label}
            variant={action.destructive ? 'destructive' : 'plain'}
            icon={action.icon}
            disabled={action.disabled || isProcessing}
            onClick={action.onClick}
            aria-label={action.label}
            className="px-2.5 sm:px-3"
          >
            <span className="hidden sm:inline">{action.label}</span>
          </Button>
        ))}

        {onClear !== null ? (
          <Button
            variant="plain"
            onClick={onClear}
            disabled={!hasSelection || isProcessing}
            className="px-2.5 sm:px-3"
          >
            Clear
          </Button>
        ) : null}

        {onDone !== null ? (
          <Button
            variant="filled"
            size="icon"
            onClick={onDone}
            disabled={isProcessing}
            aria-label="Finish selecting media"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </Button>
        ) : null}
      </div>
    </GlassSurface>
  )
}
