import { Menu } from 'lucide-react'
import { FloatingButton } from '../ui/FloatingGlass'

export default function Header({ onMenuClick }: { onMenuClick: () => void }) {
  return (
    <header
      data-navigation-toggle
      className="absolute left-[calc(16px+env(safe-area-inset-left))] top-[max(16px,env(safe-area-inset-top))] z-chrome md:hidden"
    >
      <FloatingButton
        size="regular"
        icon={<Menu />}
        aria-label="Open navigation"
        onClick={onMenuClick}
      />
    </header>
  )
}
