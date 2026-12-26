import { useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { ApiError } from '../../api'
import { register, signIn, type Account, type AccountRole } from './accountApi'
import { signInReturn } from './signInReturn'
import { BrandLogo } from '../layout/BrandLogo'

type Props = {
  mode: 'login' | 'register'
  onSignIn: (account: Account) => void
}

function submissionError(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Проверьте email и пароль.'
    if (error.status === 409) return 'Аккаунт с таким email уже существует.'
    if (error.status === 403) return 'Запрос не удалось подтвердить. Попробуйте ещё раз.'
    if (error.status === 400 && error.detail?.includes('72 bytes')) return 'Пароль слишком длинный. Выберите более короткий.'
    if (error.status === 400) return 'Проверьте, правильно ли заполнены поля.'
  }
  return 'Не удалось отправить запрос. Попробуйте ещё раз.'
}

export function AccountForm({ mode, onSignIn }: Props) {
  const isRegistration = mode === 'register'
  const navigate = useNavigate()
  const location = useLocation()
  const registeredEmail = location.state?.registeredEmail as string | undefined
  const returnTo = signInReturn(location.state?.returnTo)
  const requestedRole = new URLSearchParams(location.search).get('role')
  const [email, setEmail] = useState(registeredEmail ?? '')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [role, setRole] = useState<AccountRole | null>(
    isRegistration && (requestedRole === 'CUSTOMER' || requestedRole === 'FREELANCER') ? requestedRole : null,
  )
  const [pending, setPending] = useState(false)
  const [errorMessage, setErrorMessage] = useState('')
  const [emailTaken, setEmailTaken] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    setPending(true)
    setErrorMessage('')
    setEmailTaken(false)

    try {
      if (isRegistration) {
        if (role === null) {
          setErrorMessage('Выберите роль на платформе.')
          return
        }
        const { emailVerificationRequired } = await register(email.trim(), password, role)
        navigate(emailVerificationRequired ? '/check-email' : '/login', {
          replace: true,
          state: { registeredEmail: email.trim(), afterRegistration: true, returnTo },
        })
      } else {
        const account = await signIn(email.trim(), password)
        onSignIn(account)
      }
    } catch (error) {
      setErrorMessage(submissionError(error))
      setEmailTaken(isRegistration && error instanceof ApiError && error.status === 409)
    } finally {
      setPending(false)
    }
  }

  return (
    <main className="account-page">
      <section className="account-panel">
        <BrandLogo className="account-brand" />
        <h1>{isRegistration ? 'Создать аккаунт' : 'Вход в аккаунт'}</h1>
        {!isRegistration && location.state?.afterRegistration && !errorMessage && (
          <p className="notice" role="status">Аккаунт создан. Войдите с вашим паролем.</p>
        )}
        <form className="field-layout" onSubmit={handleSubmit} aria-busy={pending}>
          {isRegistration && (
            <fieldset className="role-fieldset" aria-describedby="role-hint">
              <legend>Роль на платформе</legend>
              <label className="role-choice">
                <input type="radio" name="role" value="CUSTOMER" checked={role === 'CUSTOMER'} required
                  onChange={() => setRole('CUSTOMER')} />
                <span><strong>Заказчик</strong><small>Публикуйте задачи.</small></span>
              </label>
              <label className="role-choice">
                <input type="radio" name="role" value="FREELANCER" checked={role === 'FREELANCER'} required
                  onChange={() => setRole('FREELANCER')} />
                <span><strong>Исполнитель</strong><small>Смотрите опубликованные задачи.</small></span>
              </label>
              <p id="role-hint" className="field-note">Роль выбирается при регистрации. Сейчас изменить её нельзя.</p>
            </fieldset>
          )}
          <label htmlFor="account-email">Email</label>
          <input id="account-email" type="email" autoComplete="username" maxLength={255}
            aria-invalid={emailTaken || undefined} aria-describedby={emailTaken ? 'email-error' : undefined}
            value={email} onChange={(event) => {
              setEmail(event.target.value)
              if (emailTaken) {
                setEmailTaken(false)
                setErrorMessage('')
              }
            }} required />
          {emailTaken && (
            <p id="email-error" className="error-message" role="alert">{errorMessage} <Link to="/login" state={{ returnTo }}>Войти</Link></p>
          )}
          <label htmlFor="account-password">Пароль</label>
          <div className="password-field">
            <input id="account-password" type={showPassword ? 'text' : 'password'}
              autoComplete={isRegistration ? 'new-password' : 'current-password'}
              value={password} onChange={(event) => setPassword(event.target.value)} required />
            <button type="button" className="text-button" aria-controls="account-password"
              onClick={() => setShowPassword(!showPassword)}>{showPassword ? 'Скрыть' : 'Показать'}</button>
          </div>
          {errorMessage && !emailTaken && <p className="error-message" role="alert">{errorMessage}</p>}
          <button type="submit" disabled={pending}>
            {pending ? (isRegistration ? 'Создаём аккаунт…' : 'Входим…') : (isRegistration ? 'Зарегистрироваться' : 'Войти')}
          </button>
        </form>
        {!isRegistration && (
          <div className="account-switch account-help">
            <Link to="/forgot-password" state={{ registeredEmail: email, returnTo }}>Забыли пароль?</Link>
            <Link to="/check-email" state={{ registeredEmail: email, returnTo }}>Подтвердить почту</Link>
          </div>
        )}
        <p className="account-switch">
          {isRegistration ? 'Уже есть аккаунт? ' : 'Впервые на платформе? '}
          <Link to={isRegistration ? '/login' : '/register'} state={{ returnTo }}>{isRegistration ? 'Войти' : 'Зарегистрироваться'}</Link>
        </p>
      </section>
    </main>
  )
}
