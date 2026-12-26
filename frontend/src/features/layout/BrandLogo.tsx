import { Link } from 'react-router'
import logo from '../landing/assets/opus-logo.png'

export function BrandLogo({ to = '/', className = '' }: { to?: string; className?: string }) {
  return (
    <Link className={`app-brand ${className}`} to={to} aria-label="Opus — на главную">
      <img src={logo} alt="" />
    </Link>
  )
}
