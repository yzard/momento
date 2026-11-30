import { forwardRef, type ButtonHTMLAttributes, type ReactNode } from 'react'
import { Loader2 } from 'lucide-react'
import { cn } from '../../lib/utils'
import { GLASS_MATERIAL_CLASS } from './GlassSurface'

export type ButtonVariant =
  'filled' | 'tinted' | 'glass' | 'plain' | 'destructive' | 'destructive-filled'

export type ButtonSize = 'md' | 'sm' | 'icon'

const VARIANT_CLASSES: Record<ButtonVariant, string> = {
  filled: 'bg-primary text-primary-foreground hover:opacity-90',
  tinted: 'bg-secondary text-secondary-foreground hover:bg-secondary/80',
  glass: cn(
    GLASS_MATERIAL_CLASS.chrome,
    'glass-foreground relative overflow-hidden after:pointer-events-none after:absolute after:inset-0 after:transition-colors hover:after:bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))]'
  ),
  plain:
    'bg-transparent text-foreground hover:bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))]',
  destructive: 'bg-transparent text-destructive hover:bg-destructive/10',
  'destructive-filled': 'bg-destructive text-destructive-foreground hover:opacity-90',
}

const SIZE_CLASSES: Record<ButtonSize, string> = {
  md: 'h-11 px-4 text-button rounded-full',
  sm: 'h-8 px-3 text-callout font-semibold rounded-full',
  icon: 'h-11 w-11 p-0 rounded-full',
}

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant
  size?: ButtonSize
  icon?: ReactNode
  loading?: boolean
  fullWidth?: boolean
}

const Button = forwardRef<HTMLButtonElement, ButtonProps>(function Button(
  {
    variant = 'filled',
    size = 'md',
    icon,
    loading = false,
    fullWidth = false,
    disabled,
    type = 'button',
    className,
    children,
    ...props
  },
  ref
) {
  const isDisabled = Boolean(disabled || loading)

  return (
    <button
      ref={ref}
      type={type}
      disabled={isDisabled}
      aria-busy={loading || undefined}
      className={cn(
        'press inline-flex shrink-0 cursor-pointer items-center justify-center gap-2 select-none whitespace-nowrap transition-[background-color,color,opacity,transform] duration-quick ease-standard focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background disabled:cursor-not-allowed disabled:opacity-40',
        VARIANT_CLASSES[variant],
        SIZE_CLASSES[size],
        fullWidth && 'w-full rounded-md',
        className
      )}
      {...props}
    >
      {loading ? (
        <Loader2 className="h-4 w-4 shrink-0 animate-spin" aria-hidden="true" />
      ) : icon ? (
        <span className="inline-flex shrink-0 items-center justify-center" aria-hidden="true">
          {icon}
        </span>
      ) : null}
      {children}
    </button>
  )
})

export default Button
