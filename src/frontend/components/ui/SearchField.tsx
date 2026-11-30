import { useRef, type KeyboardEvent } from 'react'
import { Search, X } from 'lucide-react'
import { cn } from '../../lib/utils'
import GlassSurface from './GlassSurface'

export interface SearchFieldProps {
  value: string
  onChange: (value: string) => void
  placeholder?: string
  ariaLabel?: string
  surface?: 'glass' | 'tinted'
  className?: string
}

export default function SearchField({
  value,
  onChange,
  placeholder = 'Search',
  ariaLabel = 'Search',
  surface = 'glass',
  className,
}: SearchFieldProps) {
  const inputRef = useRef<HTMLInputElement>(null)

  const handleKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key !== 'Escape') return
    event.preventDefault()
    if (value) {
      onChange('')
    }
    inputRef.current?.blur()
  }

  const content = (
    <>
      <Search
        className={cn(
          'pointer-events-none ml-3.5 h-4 w-4 shrink-0',
          surface === 'glass' ? 'glass-secondary' : 'text-muted-foreground'
        )}
        aria-hidden="true"
      />
      <input
        ref={inputRef}
        type="search"
        value={value}
        onChange={(event) => onChange(event.target.value)}
        onKeyDown={handleKeyDown}
        placeholder={placeholder}
        aria-label={ariaLabel}
        className={cn(
          'h-full w-full min-w-0 bg-transparent px-2.5 text-body outline-none [&::-webkit-search-cancel-button]:hidden',
          surface === 'glass'
            ? 'glass-foreground placeholder:text-[hsl(var(--glass-secondary-foreground))]'
            : 'text-secondary-foreground placeholder:text-muted-foreground'
        )}
      />
      {value.length > 0 ? (
        <button
          type="button"
          onClick={() => {
            onChange('')
            inputRef.current?.focus()
          }}
          aria-label="Clear search"
          className="mr-1.5 flex h-8 w-8 shrink-0 cursor-pointer items-center justify-center rounded-full focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          <span
            className={cn(
              'flex h-5 w-5 items-center justify-center rounded-full transition-colors',
              surface === 'glass'
                ? 'bg-[hsl(var(--foreground)/0.18)] glass-foreground hover:bg-[hsl(var(--foreground)/0.28)]'
                : 'bg-foreground/15 text-foreground hover:bg-foreground/25'
            )}
          >
            <X className="h-3 w-3" aria-hidden="true" strokeWidth={2.5} />
          </span>
        </button>
      ) : null}
    </>
  )

  const sharedClasses = cn(
    'relative flex h-11 w-full items-center rounded-full transition-shadow focus-within:ring-2 focus-within:ring-ring focus-within:ring-offset-2 focus-within:ring-offset-background',
    className
  )

  if (surface === 'glass') {
    return (
      <GlassSurface material="chrome" className={sharedClasses}>
        {content}
      </GlassSurface>
    )
  }

  return <div className={cn(sharedClasses, 'bg-secondary')}>{content}</div>
}
