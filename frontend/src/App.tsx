import { useEffect, useState } from 'react'
import { Link, Navigate, NavLink, Route, Routes, useLocation, useNavigate } from 'react-router'
import { AccountEmailConfirmPage, AccountEmailRequestPage } from './features/account/AccountEmailPage'
import { AccountForm } from './features/account/AccountForm'
import { getCurrentAccount, roleNames, signOut, type Account } from './features/account/accountApi'
import { ProfilePage } from './features/profile/ProfilePage'
import { PublicProfilePage } from './features/profile/PublicProfilePage'
import { DraftEditor, EditDraftPage } from './features/tasks/DraftEditor'
import { TaskDetailsPage } from './features/tasks/TaskDetailsPage'
import { TaskListPage } from './features/tasks/TaskListPage'
import './App.css'

export default function App() {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const [account, setAccount] = useState<Account | null | undefined>(undefined)
  const [loadError, setLoadError] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const [signingOut, setSigningOut] = useState(false)
  const [signOutError, setSignOutError] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    getCurrentAccount(controller.signal).then((user) => {
      if (!controller.signal.aborted) setAccount(user)
    }).catch(() => {
      if (!controller.signal.aborted) setLoadError(true)
    })
    return () => controller.abort()
  }, [attempt])

  async function handleSignOut() {
    setSigningOut(true)
    setSignOutError(false)
    try {
      await signOut()
      setAccount(null)
      navigate('/login', { replace: true })
    } catch {
      setSignOutError(true)
    } finally {
      setSigningOut(false)
    }
  }

  if (pathname === '/check-email') return <AccountEmailRequestPage key={pathname} purpose="verification" />
  if (pathname === '/verify-email') return <AccountEmailConfirmPage key={pathname} purpose="verification" />
  if (pathname === '/forgot-password') return <AccountEmailRequestPage key={pathname} purpose="password-reset" />
  if (pathname === '/reset-password') return <AccountEmailConfirmPage key={pathname} purpose="password-reset" />

  if (loadError) {
    return (
      <main className="workspace workspace-narrow">
        <h1>Не удалось подключиться</h1>
        <p>Проверьте, работает ли сервер, и попробуйте ещё раз.</p>
        <button type="button" onClick={() => {
          setLoadError(false)
          setAttempt(attempt + 1)
        }}>Повторить</button>
      </main>
    )
  }

  if (account === undefined) {
    return <main className="workspace" role="status">Проверяем сессию…</main>
  }

  if (account === null) {
    return (
      <Routes>
        <Route path="/login" element={<AccountForm key="login" mode="login" onSignIn={setAccount} />} />
        <Route path="/register" element={<AccountForm key="register" mode="register" onSignIn={setAccount} />} />
        <Route path="*" element={<Navigate to="/login" replace />} />
      </Routes>
    )
  }

  const isCustomer = account.role === 'CUSTOMER'
  const isFreelancer = account.role === 'FREELANCER'
  return (
    <>
      <header className="site-header">
        <div className="header-layout">
          <Link className="wordmark" to="/tasks">Платформа цифровых задач</Link>
          <nav aria-label="Разделы">
            <NavLink to="/tasks" end>Лента</NavLink>
            {isCustomer && <NavLink to="/tasks/mine">Мои задачи</NavLink>}
            {isFreelancer && <NavLink to="/profile">Мой профиль</NavLink>}
          </nav>
          <div className="session-controls">
            <span className="session-email">{account.email} · {roleNames[account.role]}</span>
            <button type="button" className="secondary" disabled={signingOut} onClick={() => void handleSignOut()}>
              {signingOut ? 'Выходим…' : 'Выйти'}
            </button>
          </div>
        </div>
      </header>
      {signOutError && <p className="workspace error-message" role="alert">Не удалось выйти. Попробуйте ещё раз.</p>}
      <Routes>
        <Route path="/tasks" element={<TaskListPage key="feed" mine={false} />} />
        <Route path="/tasks/:id" element={<TaskDetailsPage />} />
        {isCustomer && <Route path="/tasks/mine" element={<TaskListPage key="mine" mine />} />}
        {isCustomer && <Route path="/tasks/new" element={<DraftEditor />} />}
        {isCustomer && <Route path="/tasks/:id/edit" element={<EditDraftPage />} />}
        {isFreelancer && <Route path="/profile" element={<ProfilePage userId={account.id} />} />}
        <Route path="/freelancers/:id" element={<PublicProfilePage />} />
        <Route path="*" element={<Navigate to="/tasks" replace />} />
      </Routes>
    </>
  )
}
