import type { ReactNode } from 'react'
import { CheckSquare2, X } from 'lucide-react'
import { cn } from '../../lib/utils'
import Button from './Button'
import { FloatingGroup, FloatingGroupItem } from './FloatingGlass'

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
    <FloatingGroup
      size="large"
      role="toolbar"
      aria-label="Media selection"
      className={cn(
        'fixed bottom-[max(16px,env(safe-area-inset-bottom))] left-1/2 z-dock flex w-[calc(100%-2rem)] max-w-[720px] -translate-x-1/2 items-center justify-between gap-2 rounded-full animate-dock-in motion-reduce:animate-fade-in',
        className
      )}
    >
      <div className="flex min-w-0 items-center gap-3 pl-1">
        <p className="shrink-0 text-callout font-semibold tabular-nums">{selectedCount} selected</p>
        {leadingContent}
      </div>

      <div className="flex min-w-0 items-center gap-1 overflow-x-auto">
        {actions.map((action) => (
          <FloatingGroupItem
            key={action.label}
            icon={action.icon}
            label={action.label}
            showLabel="sm"
            disabled={action.disabled || isProcessing}
            onClick={action.onClick}
          />
        ))}
        {onClear && (
          <FloatingGroupItem
            label="Clear"
            showLabel="always"
            onClick={onClear}
            disabled={!hasSelection || isProcessing}
          />
        )}
        {onDone && (
          <FloatingGroupItem
            label="Finish selecting media"
            icon={<X />}
            showLabel="never"
            onClick={onDone}
            disabled={isProcessing}
          />
        )}
      </div>
    </FloatingGroup>
  )
}
