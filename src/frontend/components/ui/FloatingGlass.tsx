import {
  forwardRef,
  useLayoutEffect,
  useRef,
  type ButtonHTMLAttributes,
  type CSSProperties,
  type HTMLAttributes,
  type ReactNode,
} from 'react'
import { cn } from '../../lib/utils'

export type FloatingSize = 'regular' | 'large' | 'compact'
export const FLOATING_SIZE_PX = {
  regular: { box: 44, hit: 44, icon: 22 },
  large: { box: 48, hit: 48, icon: 24 },
  compact: { box: 36, hit: 44, icon: 18 },
} as const

function sizeStyle(size: FloatingSize): CSSProperties {
  const { box, hit, icon } = FLOATING_SIZE_PX[size]
  return {
    '--slot': box + 'px',
    '--icon': icon + 'px',
    '--hit-extension': (box - hit) / 2 + 'px',
    minHeight: box,
  } as CSSProperties
}

type FloatingButtonProps = Omit<ButtonHTMLAttributes<HTMLButtonElement>, 'children'> & {
  size: FloatingSize
} & (
    | { icon: ReactNode; children?: never; 'aria-label': string }
    | { children: string; icon?: ReactNode }
  )

export const FloatingButton = forwardRef<HTMLButtonElement, FloatingButtonProps>(
  function FloatingButton({ size, icon, children, className, ...props }, ref) {
    const { box } = FLOATING_SIZE_PX[size]
    return (
      <button
        {...props}
        ref={ref}
        type="button"
        data-floating-size={size}
        style={{
          ...sizeStyle(size),
          height: children ? undefined : box,
          width: children ? undefined : box,
        }}
        className={cn(
          'floating-glass floating-action inline-flex shrink-0 items-center justify-center gap-2 rounded-full',
          children && 'px-4',
          className
        )}
      >
        <span className="floating-content inline-flex items-center gap-2">
          {icon}
          {children}
        </span>
      </button>
    )
  }
)

export function FloatingSurface({
  size,
  shape,
  as: Tag = 'div',
  className,
  ...props
}: HTMLAttributes<HTMLElement> & {
  size: FloatingSize
  shape: 'circle' | 'capsule'
  as?: 'div' | 'span'
}) {
  const { box } = FLOATING_SIZE_PX[size]
  return (
    <Tag
      {...props}
      data-floating-size={size}
      style={{ ...sizeStyle(size), minWidth: shape === 'circle' ? box : undefined }}
      className={cn('floating-glass rounded-full', className)}
    />
  )
}

export function FloatingGroup({
  size,
  children,
  className,
  role = 'toolbar',
  ...props
}: HTMLAttributes<HTMLDivElement> & { size: FloatingSize; 'aria-label': string }) {
  const ref = useRef<HTMLDivElement>(null)
  useLayoutEffect(() => {
    const group = ref.current!
    const update = () => {
      const buttons = Array.from(group.querySelectorAll<HTMLButtonElement>('button:enabled'))
      const active =
        buttons.find((b) => b === document.activeElement) ??
        buttons.find((b) => b.tabIndex === 0) ??
        buttons[0]
      buttons.forEach((b) => {
        b.tabIndex = b === active ? 0 : -1
      })
    }
    update()
    const observer = new MutationObserver(update)
    observer.observe(group, {
      childList: true,
      attributes: true,
      attributeFilter: ['disabled'],
      subtree: true,
    })
    group.addEventListener('focusin', update)
    return () => {
      observer.disconnect()
      group.removeEventListener('focusin', update)
    }
  }, [])
  return (
    <div
      {...props}
      ref={ref}
      role={role}
      data-floating-size={size}
      style={sizeStyle(size)}
      className={cn('floating-glass flex items-center rounded-full px-1', className)}
      onKeyDown={(event) => {
        if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return
        const buttons = Array.from(
          event.currentTarget.querySelectorAll<HTMLButtonElement>('button:enabled')
        )
        if (!buttons.length) return
        const i = buttons.indexOf(document.activeElement as HTMLButtonElement)
        const next =
          event.key === 'Home'
            ? 0
            : event.key === 'End'
              ? buttons.length - 1
              : (i + (event.key === 'ArrowRight' ? 1 : -1) + buttons.length) % buttons.length
        event.preventDefault()
        buttons[next]?.focus()
      }}
    >
      {children}
    </div>
  )
}

export function FloatingGroupItem({
  icon,
  label,
  showLabel,
  selected,
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & {
  icon?: ReactNode
  label: string
  showLabel: 'always' | 'sm' | 'never'
  selected?: boolean
}) {
  return (
    <button
      {...props}
      aria-label={label}
      aria-pressed={selected}
      type="button"
      className={cn(
        'floating-action floating-slot flex shrink-0 items-center justify-center gap-2 rounded-full',
        showLabel === 'sm' && 'sm:px-4',
        showLabel === 'always' && 'px-4'
      )}
    >
      <span className="floating-content inline-flex items-center gap-2">
        {icon}
        {showLabel !== 'never' && (
          <span className={showLabel === 'sm' ? 'hidden sm:inline' : undefined}>{label}</span>
        )}
      </span>
    </button>
  )
}

export function FloatingStatus({
  children,
  className,
}: {
  children: ReactNode
  className?: string
}) {
  return (
    <FloatingSurface
      size="regular"
      shape="capsule"
      role="status"
      aria-live="polite"
      className={cn('flex items-center gap-2 px-4', className)}
    >
      {children}
    </FloatingSurface>
  )
}
