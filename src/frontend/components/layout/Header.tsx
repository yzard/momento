import { Menu } from 'lucide-react'
import Button from '../ui/Button'

export default function Header({ onMenuClick }: { onMenuClick: () => void }) {
  return (
    <header className="absolute left-4 top-4 z-chrome md:hidden">
      <Button
        variant="glass"
        size="icon"
        aria-label="Open navigation"
        onClick={onMenuClick}
        className="shadow-float"
      >
        <Menu className="h-5 w-5" aria-hidden="true" />
      </Button>
    </header>
  )
}
