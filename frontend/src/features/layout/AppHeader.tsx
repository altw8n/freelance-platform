import { useState } from 'react'
import { Link, NavLink } from 'react-router'
import { roleNames, type Account } from '../account/accountApi'

type Props = {
  account: Account
  signingOut: boolean
  onSignOut: () => void
}

export function AppHeader({ account, signingOut, onSignOut }: Props) {
  const [menuOpen, setMenuOpen] = useState(false)
  const isCustomer = account.role === 'CUSTOMER'
  const isFreelancer = account.role === 'FREELANCER'
  const closeMenu = () => setMenuOpen(false)

  return (
    <header className="app-header">
      <div className="app-header-inner">
        <Link className="brand-mark-link" to="/" aria-label="На главную">
          <span className="brand-mark" aria-hidden="true" />
        </Link>
        <button
          className="nav-toggle"
          type="button"
          aria-expanded={menuOpen}
          aria-controls="app-navigation"
          onClick={() => setMenuOpen((open) => !open)}
        >
          {menuOpen ? 'Скрыть разделы' : 'Разделы'}
        </button>
        <nav id="app-navigation" className={`app-navigation${menuOpen ? ' is-open' : ''}`} aria-label="Разделы">
          <NavLink to="/tasks" end onClick={closeMenu}>Лента задач</NavLink>
          {isCustomer && <NavLink to="/tasks/mine" onClick={closeMenu}>Мои задачи</NavLink>}
          {isFreelancer && <NavLink to="/applications/mine" onClick={closeMenu}>Мои отклики</NavLink>}
          {isFreelancer && <NavLink to="/orders/mine" onClick={closeMenu}>Мои заказы</NavLink>}
          <NavLink to="/messages" onClick={closeMenu}>Сообщения</NavLink>
          <NavLink to="/reports/mine" onClick={closeMenu}>Обращения</NavLink>
          {account.isOperator && <NavLink to="/operator/reports" onClick={closeMenu}>Модерация</NavLink>}
          {isFreelancer && <NavLink to="/profile" onClick={closeMenu}>Профиль</NavLink>}
        </nav>
        <div className="session-controls">
          <span className="session-email">{account.email}<span aria-hidden="true"> · </span>{roleNames[account.role]}</span>
          <button type="button" className="button button-quiet" disabled={signingOut} onClick={onSignOut}>
            {signingOut ? 'Выходим…' : 'Выйти'}
          </button>
        </div>
      </div>
    </header>
  )
}
