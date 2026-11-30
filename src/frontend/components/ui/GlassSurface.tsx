import { forwardRef, type HTMLAttributes } from 'react'
import { cn } from '../../lib/utils'

export type GlassMaterial = 'chrome' | 'header' | 'thick'
export type GlassSurfaceElement = 'div' | 'header' | 'nav' | 'aside'

export const GLASS_MATERIAL_CLASS: Record<GlassMaterial, string> = {
  chrome: 'glass-chrome',
  header: 'glass-header',
  thick: 'glass-thick',
}

export interface GlassSurfaceProps extends HTMLAttributes<HTMLElement> {
  material: GlassMaterial
  as?: GlassSurfaceElement
}

const GlassSurface = forwardRef<HTMLElement, GlassSurfaceProps>(function GlassSurface(
  { material, as = 'div', className, children, ...props },
  ref
) {
  const Component = as
  return (
    <Component
      ref={ref as never}
      className={cn(GLASS_MATERIAL_CLASS[material], className)}
      {...props}
    >
      {children}
    </Component>
  )
})

export default GlassSurface
