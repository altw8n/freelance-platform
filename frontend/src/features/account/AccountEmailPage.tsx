import { useState, type FormEvent, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router'
import { ApiError } from '../../api'
import { confirmAccountLink, requestAccountLink, type AccountLinkPurpose } from './accountApi'
import { signInReturn } from './signInReturn'
import { BrandLogo } from '../layout/BrandLogo'

export function AccountEmailRequestPage({ purpose }: { purpose: AccountLinkPurpose }) {
  const { state } = useLocation()
  const isVerification = purpose === 'verification'
  const [email, setEmail] = useState(typeof state?.registeredEmail === 'string' ? state.registeredEmail : '')
  const [pending, setPending] = useState(false)
  const [sent, setSent] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    setPending(true)
    setSent(false)
    setError('')
    try {
      await requestAccountLink(purpose, email.trim())
      setSent(true)
    } catch (failure) {
      setError(emailFlowError(failure, 'Не удалось отправить запрос. Попробуйте ещё раз.'))
    } finally {
      setPending(false)
    }
  }

  return (
    <EmailPanel title={isVerification ? 'Подтверждение почты' : 'Сброс пароля'}>
      {state?.afterRegistration && isVerification && !sent && (
        <p className="notice" role="status">Проверьте почту и откройте ссылку из письма. Если письма нет, запросите его повторно.</p>
      )}
      <form className="field-layout" onSubmit={(event) => void submit(event)} aria-busy={pending}>
        <label htmlFor="email-link-address">Email</label>
        <input id="email-link-address" type="email" autoComplete="email" maxLength={255} required
          value={email} disabled={pending} onChange={(event) => {
            setEmail(event.target.value)
            setSent(false)
            setError('')
          }} />
        {sent && <p className="notice" role="status">
          {isVerification ? 'Если адрес ещё не подтверждён, мы отправим письмо.' : 'Если аккаунт с таким адресом существует, мы отправим письмо.'}
        </p>}
        {error && <p className="error-message" role="alert">{error}</p>}
        <button type="submit" disabled={pending}>
          {pending ? 'Отправляем запрос…' : isVerification ? 'Запросить письмо' : 'Отправить ссылку для сброса'}
        </button>
      </form>
      <p className="account-switch"><Link to="/login" state={{ returnTo: signInReturn(state?.returnTo) }}>Вернуться ко входу</Link></p>
    </EmailPanel>
  )
}

export function AccountEmailConfirmPage({ purpose }: { purpose: AccountLinkPurpose }) {
  const { hash } = useLocation()
  const token = new URLSearchParams(hash.slice(1)).get('token')
  const isVerification = purpose === 'verification'
  const requestPath = isVerification ? '/check-email' : '/forgot-password'
  const title = isVerification ? 'Подтвердить почту' : 'Новый пароль'
  const [password, setPassword] = useState('')
  const [pending, setPending] = useState(false)
  const [confirmed, setConfirmed] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!token || pending) return
    if (!password.trim() || new TextEncoder().encode(password).length > 72) {
      setError('Введите пароль длиной не более 72 байт.')
      return
    }
    setPending(true)
    setError('')
    try {
      await confirmAccountLink(purpose, token, password)
      setPassword('')
      setConfirmed(true)
    } catch (failure) {
      setError(emailFlowError(failure, isVerification
        ? 'Не удалось подтвердить почту. Проверьте пароль и попробуйте ещё раз.'
        : 'Не удалось изменить пароль. Попробуйте ещё раз.'))
    } finally {
      setPending(false)
    }
  }

  return (
    <EmailPanel title={title}>
      {confirmed ? (
        <p className="notice" role="status">
          {isVerification ? 'Почта подтверждена. Теперь можно войти.' : 'Пароль изменён. Войдите с новым паролем.'}
        </p>
      ) : token && /^[A-Za-z0-9_-]{43}$/.test(token) ? (
        <form className="field-layout" onSubmit={(event) => void submit(event)} aria-busy={pending}>
          <label htmlFor="email-link-password">{isVerification ? 'Пароль, заданный при регистрации' : 'Новый пароль'}</label>
          <input id="email-link-password" type="password" autoComplete={isVerification ? 'current-password' : 'new-password'}
            value={password} required disabled={pending} onChange={(event) => setPassword(event.target.value)} />
          {error && <p className="error-message" role="alert">{error}</p>}
          <button type="submit" disabled={pending}>
            {pending ? 'Сохраняем…' : isVerification ? 'Подтвердить почту' : 'Сохранить новый пароль'}
          </button>
        </form>
      ) : <p className="error-message" role="alert">Откройте ссылку из письма или запросите новую.</p>}
      <div className="account-switch account-help">
        {!confirmed && <Link to={requestPath}>Запросить новую ссылку</Link>}
        <a href="/login">Войти</a>
      </div>
    </EmailPanel>
  )
}

function EmailPanel({ title, children }: { title: string; children: ReactNode }) {
  return (
    <main className="account-page">
      <section className="account-panel">
        <BrandLogo className="account-brand" />
        <h1>{title}</h1>
        {children}
      </section>
    </main>
  )
}

function emailFlowError(error: unknown, fallback: string): string {
  if (error instanceof ApiError) {
    if (error.status === 429) return 'Слишком много попыток. Попробуйте позже.'
    if (error.status === 400) return 'Проверьте введённые данные. Если срок ссылки истёк, запросите новую.'
  }
  return fallback
}
