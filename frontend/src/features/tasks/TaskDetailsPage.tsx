import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../api'
import {
  getTaskDetails, listApplications, selectApplication, sendApplication,
  type TaskApplication, type TaskDetails,
} from './applicationsApi'
import { budgetLabel, categoryLabels, experienceLabels, formatRubles, pricingLabels, taskStatusLabel, type PricingType } from './tasksApi'

const maxInteger = 2_147_483_647
const applicationStatus: Partial<Record<NonNullable<TaskDetails['applicationState']>, string>> = {
  SENT: 'Вы уже откликнулись на эту задачу.',
  SELECTED: 'Заказчик выбрал вас для этой задачи.',
  NOT_SELECTED: 'Заказчик выбрал другого исполнителя.',
  CLOSED: 'Заказчик уже выбрал исполнителя. Приём откликов завершён.',
}

export function TaskDetailsPage() {
  const { id } = useParams()
  return id ? <TaskDetailsContent key={id} id={id} /> : null
}

function TaskDetailsContent({ id }: { id: string }) {
  const [details, setDetails] = useState<TaskDetails>()
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const markAgreement = useCallback(() => {
    setDetails((current) => current && current.task.status === 'OPEN'
      ? { ...current, task: { ...current.task, status: 'AGREEMENT' } }
      : current)
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    getTaskDetails(id, controller.signal).then((value) => {
      if (!controller.signal.aborted) setDetails(value)
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return
      setError(failure instanceof ApiError && failure.status === 404
        ? 'Задача недоступна.'
        : 'Не удалось загрузить задачу. Обновите страницу.')
    })
    return () => controller.abort()
  }, [id, attempt])

  if (!details) {
    return (
      <main className="workspace workspace-narrow task-details">
        <Link to="/tasks">Лента</Link>
        {error ? <p className="error-message" role="alert">{error}</p> : <p role="status">Загружаем задачу…</p>}
      </main>
    )
  }

  const { task, isOwner, applicationState, canEdit } = details
  const budget = budgetLabel(task.budget)
  const statusMessage = applicationState && applicationStatus[applicationState]
  return (
    <main className="workspace workspace-narrow task-details">
      <header>
        <Link to={isOwner ? '/tasks/mine' : '/tasks'}>{isOwner ? 'Мои задачи' : 'Лента'}</Link>
        <h1>{task.title ?? 'Задача'}</h1>
      </header>
      <p className="field-note">Статус: {taskStatusLabel[task.status]}</p>
      {canEdit && task.status === 'OPEN' && <p><Link to={`/tasks/${id}/edit`}>Редактировать задачу</Link></p>}
      {budget && <p className="task-budget">Бюджет: {budget}</p>}
      {task.category && <p className="field-note">Категория: {categoryLabels[task.category]}</p>}
      {task.experienceLevel && <p className="field-note">Уровень: {experienceLabels[task.experienceLevel]}</p>}
      {task.estimatedDays && <p className="field-note">Предполагаемый срок: {task.estimatedDays} дн.</p>}
      {task.description && <p className="task-description">{task.description}</p>}
      {statusMessage && <p className="notice" role="status">{statusMessage}</p>}
      {applicationState === 'PROFILE_REQUIRED' && (
        <p className="notice">
          Чтобы откликнуться, <Link to={`/profile?task=${id}`}>заполните профиль</Link>. Укажите имя и фамилию,
          добавьте хотя бы один навык и один проект.
        </p>
      )}
      {applicationState === 'AVAILABLE' && (
        <ApplicationForm id={id} initialPricing={task.budget.pricingType} version={task.publicationVersion}
          onConflict={() => setAttempt((current) => current + 1)} />
      )}
      {isOwner && <ApplicationsList id={id} onSelection={markAgreement} />}
    </main>
  )
}

function ApplicationForm({ id, initialPricing, version, onConflict }: {
  id: string
  initialPricing: PricingType
  version: number
  onConflict: () => void
}) {
  const [pending, setPending] = useState(false)
  const [sent, setSent] = useState(false)
  const [error, setError] = useState('')
  const [pricingType, setPricingType] = useState(initialPricing)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return

    const data = new FormData(event.currentTarget)
    const terms = String(data.get('terms') ?? '').trim()
    if (!terms) {
      setError('Опишите условия выполнения.')
      return
    }

    setPending(true)
    setError('')
    try {
      await sendApplication(id, {
        price: Number(data.get('price')),
        durationDays: Number(data.get('durationDays')),
        terms,
        pricingType,
        expectedTaskVersion: version,
      })
      setSent(true)
    } catch (failure) {
      setError(applicationErrorMessage(failure))
      if (failure instanceof ApiError && failure.status === 409) onConflict()
    } finally {
      setPending(false)
    }
  }

  if (sent) return <p className="notice" role="status">Отклик отправлен.</p>

  return (
    <section className="task-details-section">
      <h2>Откликнуться</h2>
      <form className="field-layout editor-form" onSubmit={(event) => void submit(event)} aria-busy={pending}>
        <label htmlFor="application-pricing">Тип цены</label>
        <select id="application-pricing" value={pricingType} disabled={pending}
          onChange={(event) => setPricingType(event.target.value as PricingType)}>
          {Object.entries(pricingLabels).map(([value, name]) => <option key={value} value={value}>{name}</option>)}
        </select>
        <label htmlFor="application-price">{pricingType === 'HOURLY' ? 'Ваша ставка, ₽/час' : 'Ваша цена, ₽ за работу'}</label>
        <input id="application-price" name="price" type="number" min={1} max={maxInteger}
          step={1} required disabled={pending} />
        <label htmlFor="application-duration">Срок, календарных дней</label>
        <input id="application-duration" name="durationDays" type="number" min={1} max={maxInteger}
          step={1} required disabled={pending} />
        <label htmlFor="application-terms">Условия выполнения</label>
        <textarea id="application-terms" name="terms" rows={5} maxLength={2000}
          required disabled={pending} />
        {error && <p className="error-message" role="alert">{error}</p>}
        <div className="form-actions">
          <button type="submit" disabled={pending}>
            {pending ? 'Отправляем…' : 'Отправить отклик'}
          </button>
        </div>
      </form>
    </section>
  )
}

function applicationErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 401) return 'Сессия закончилась. Войдите в аккаунт снова.'
    if (error.status === 403) return 'Не удалось подтвердить отправку. Войдите снова и повторите попытку.'
    if (error.status === 404) return 'Задача недоступна.'
    if (error.status === 409 && error.detail) return error.detail
    if (error.status === 400) return 'Проверьте цену, срок и условия выполнения.'
  }
  return 'Не удалось отправить отклик. Попробуйте ещё раз.'
}

function ApplicationsList({ id, onSelection }: { id: string; onSelection: () => void }) {
  const [applications, setApplications] = useState<TaskApplication[]>()
  const [error, setError] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const [confirmingId, setConfirmingId] = useState<number>()
  const [selecting, setSelecting] = useState(false)
  const [selectionError, setSelectionError] = useState('')
  const hasSelection = applications?.some((application) => application.selected)

  useEffect(() => {
    const controller = new AbortController()
    listApplications(id, controller.signal).then((value) => {
      if (!controller.signal.aborted) {
        setApplications(value)
        if (value.some((application) => application.selected)) onSelection()
      }
    }).catch(() => {
      if (!controller.signal.aborted) setError(true)
    })
    return () => controller.abort()
  }, [id, attempt, onSelection])

  async function confirmSelection(applicationId: number) {
    if (selecting) return
    setSelecting(true)
    setSelectionError('')
    try {
      await selectApplication(id, applicationId)
      setApplications((current) => current?.map((application) => ({
        ...application,
        selected: application.id === applicationId,
      })))
      setConfirmingId(undefined)
      onSelection()
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 409) {
        setConfirmingId(undefined)
        setSelectionError('Исполнитель уже выбран. Обновляем отклики.')
        setAttempt((current) => current + 1)
      } else {
        setSelectionError('Не удалось выбрать исполнителя. Попробуйте ещё раз.')
      }
    } finally {
      setSelecting(false)
    }
  }

  return (
    <section className="task-details-section">
      <h2>Отклики</h2>
      {error && (
        <div>
          <p className="error-message" role="alert">Не удалось загрузить отклики.</p>
          <button type="button" className="secondary" onClick={() => {
            setError(false)
            setAttempt(attempt + 1)
          }}>Повторить</button>
        </div>
      )}
      {!error && !applications && <p role="status">Загружаем отклики…</p>}
      {applications?.length === 0 && <p className="empty-state">Откликов пока нет.</p>}
      {selectionError && <p className="error-message" role="alert">{selectionError}</p>}
      {applications && applications.length > 0 && (
        <ul className="task-list">
          {applications.map(({ id: applicationId, freelancerId, price, pricingType, durationDays, terms, profile, selected }) => (
            <li key={applicationId} className={selected ? 'task-item expanded' : 'task-item'}>
              <h3>{[profile.lastName, profile.firstName, profile.middleName].filter(Boolean).join(' ')}</h3>
              {selected && <p className="field-note" role="status">Исполнитель выбран</p>}
              {profile.specialization && <p className="field-note">{profile.specialization}</p>}
              {profile.skills?.length > 0 && <p className="field-note">{profile.skills.slice(0, 5).join(' · ')}</p>}
              <p className="task-budget">{formatRubles(price)}{pricingType === 'HOURLY' ? '/час' : ' за работу'} · Срок: {durationDays} дн.</p>
              <p className="task-description">{terms}</p>
              <Link to={`/freelancers/${freelancerId}?task=${id}`}>Профиль исполнителя</Link>
              {!hasSelection && confirmingId === undefined && (
                <div className="form-actions">
                  <button type="button" className="secondary" onClick={() => {
                    setSelectionError('')
                    setConfirmingId(applicationId)
                  }}>Выбрать исполнителя</button>
                </div>
              )}
              {confirmingId === applicationId && (
                <div>
                  <p className="field-note">После подтверждения приём откликов завершится.</p>
                  <div className="form-actions">
                    <button type="button" disabled={selecting} onClick={() => void confirmSelection(applicationId)}>
                      {selecting ? 'Сохраняем…' : 'Подтвердить выбор'}
                    </button>
                    <button type="button" className="secondary" disabled={selecting}
                      onClick={() => {
                        setConfirmingId(undefined)
                        setSelectionError('')
                      }}>Отмена</button>
                  </div>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
