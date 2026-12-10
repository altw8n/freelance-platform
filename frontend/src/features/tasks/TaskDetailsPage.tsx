import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../api'
import { messageError, openConversation } from '../messages/messagesApi'
import { reportLink } from '../reports/reportsApi'
import {
  applicationErrorMessage, applicationStateLabel, getTaskDetails, listApplications,
  proposalDate, proposalDuration, proposalPrice, selectApplication, sendApplication,
  type TaskApplication, type TaskDetails,
} from './applicationsApi'
import { budgetLabel, categoryLabels, experienceLabels, pricingLabels, taskStatusLabel, type PricingType } from './tasksApi'

const maxInteger = 2_147_483_647
const applicationStatus: Partial<Record<NonNullable<TaskDetails['applicationState']>, string>> = {
  SENT: 'Вы уже откликнулись на эту задачу.',
  SELECTED: 'Заказчик выбрал вас для этой задачи.',
  NOT_SELECTED: 'Заказчик выбрал другого исполнителя.',
  WITHDRAWN: 'Вы отозвали отклик. Повторно откликнуться на эту задачу нельзя.',
  DECLINED: 'Заказчик отклонил ваш отклик.',
  CLOSED: 'Приём откликов завершён.',
}

export function TaskDetailsPage({ freelancerId }: { freelancerId?: number }) {
  const { id } = useParams()
  return id ? <TaskDetailsContent key={id} id={id} freelancerId={freelancerId} /> : null
}

function TaskDetailsContent({ id, freelancerId }: { id: string; freelancerId?: number }) {
  const [details, setDetails] = useState<TaskDetails>()
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const refresh = useCallback(() => setAttempt((current) => current + 1), [])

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
      <header className="task-detail-heading">
        <Link to={isOwner ? '/tasks/mine' : '/tasks'}>{isOwner ? 'Мои задачи' : 'Лента'}</Link>
        <h1>{task.title ?? 'Задача'}</h1>
      </header>
      <div className="task-detail-layout">
      <section className="task-detail-main" aria-label="Описание задачи">
      <p className="task-status-line"><span className="status-dot" aria-hidden="true" />{taskStatusLabel[task.status]}</p>
      {task.description && <div className="task-description-block"><h2>О задаче</h2><p className="task-description">{task.description}</p></div>}
      {isOwner && <ApplicationsList id={id} open={task.status === 'OPEN'} onSelection={refresh} />}
      </section>
      <aside className="task-detail-rail" aria-label="Условия и действия">
      {budget && <div className="task-budget-panel"><span>БЮДЖЕТ</span><strong>{budget}</strong></div>}
      <dl className="task-facts">
        {task.category && <div><dt>Категория</dt><dd>{categoryLabels[task.category]}</dd></div>}
        {task.experienceLevel && <div><dt>Уровень</dt><dd>{experienceLabels[task.experienceLevel]}</dd></div>}
        {task.estimatedDays && <div><dt>Предполагаемый срок</dt><dd>{task.estimatedDays} дней</dd></div>}
      </dl>
      {canEdit && task.status === 'OPEN' && <Link className="button button-secondary" to={`/tasks/${id}/edit`}>Редактировать задачу</Link>}
      {details.conversationId !== null && <Link to={`/messages/${details.conversationId}`}>Открыть диалог</Link>}
      {details.hasAgreement && <Link to={`/tasks/${id}/terms`}>Условия заказа</Link>}
      {(isOwner || details.hasAgreement) && <Link to={`/tasks/${id}/result`}>Результат и история</Link>}
      {statusMessage && <p className="notice" role="status">{statusMessage}</p>}
      {applicationState === 'SELECTED' && <p><Link to="/orders/mine">Мои заказы</Link></p>}
      {applicationState === 'SENT' && <p><Link to="/applications/mine">Мои отклики</Link></p>}
      {task.status === 'AGREEMENT' && (isOwner || applicationState === 'SELECTED') && (
        <p className="notice">Следующий шаг — согласовать объём работ, цену, срок и критерии приёмки.</p>
      )}
      {applicationState === 'PROFILE_REQUIRED' && (
        <p className="notice">
          Чтобы откликнуться, <Link to={`/profile?task=${id}`}>заполните профиль</Link>. Укажите имя и фамилию,
          добавьте хотя бы один навык и один проект.
        </p>
      )}
      {applicationState === 'AVAILABLE' && freelancerId !== undefined && (
        <ApplicationForm id={id} initialPricing={task.budget.pricingType} version={task.publicationVersion}
          freelancerId={freelancerId} onConflict={refresh} />
      )}
      <p><Link to={reportLink('TASK', task.id)}>Подать обращение по задаче</Link></p>
      </aside>
      </div>
    </main>
  )
}

function ApplicationForm({ id, initialPricing, version, freelancerId, onConflict }: {
  id: string
  initialPricing: PricingType
  version: number
  freelancerId: number
  onConflict: () => void
}) {
  const [pending, setPending] = useState(false)
  const [sent, setSent] = useState(false)
  const [error, setError] = useState('')
  const [termsError, setTermsError] = useState('')
  const [pricingType, setPricingType] = useState(initialPricing)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return

    const data = new FormData(event.currentTarget)
    const terms = String(data.get('terms') ?? '').trim()
    const length = Array.from(terms).length
    if (length < 40 || length > 10_000) {
      setTermsError('Напишите предложение от 40 до 10 000 символов.')
      event.currentTarget.querySelector('textarea')?.focus()
      return
    }

    setPending(true)
    setError('')
    try {
      await sendApplication(id, {
        price: Number(data.get('price')),
        durationDays: data.get('durationDays') ? Number(data.get('durationDays')) : null,
        terms,
        pricingType,
        expectedTaskVersion: version,
      })
      setSent(true)
    } catch (failure) {
      setError(applicationErrorMessage(failure, 'Не удалось отправить отклик. Попробуйте ещё раз.'))
      if (failure instanceof ApiError && failure.status === 409) onConflict()
    } finally {
      setPending(false)
    }
  }

  if (sent) return <p className="notice" role="status">Отклик отправлен. <Link to="/applications/mine">Мои отклики</Link></p>

  return (
    <section className="task-details-section">
      <h2>Откликнуться</h2>
      <p><Link to={`/freelancers/${freelancerId}?task=${id}`}>Как заказчик увидит мой профиль</Link></p>
      <form className="field-layout editor-form" onSubmit={(event) => void submit(event)} aria-busy={pending}>
        <label htmlFor="application-terms">Предложение</label>
        <p id="application-terms-hint" className="field-note">Опишите подход, подходящие работы и готовность взяться за задачу.</p>
        <textarea id="application-terms" name="terms" rows={5} required disabled={pending}
          aria-invalid={Boolean(termsError)} aria-describedby={termsError ? 'application-terms-hint application-terms-error' : 'application-terms-hint'}
          onChange={() => setTermsError('')} />
        {termsError && <p className="error-message" id="application-terms-error" role="alert">{termsError}</p>}
        <label htmlFor="application-pricing">Тип цены</label>
        <select id="application-pricing" value={pricingType} disabled={pending}
          onChange={(event) => setPricingType(event.target.value as PricingType)}>
          {Object.entries(pricingLabels).map(([value, name]) => <option key={value} value={value}>{name}</option>)}
        </select>
        <label htmlFor="application-price">{pricingType === 'HOURLY' ? 'Ваша ставка, ₽/час' : 'Ваша цена, ₽ за работу'}</label>
        <input id="application-price" name="price" type="number" min={1} max={maxInteger}
          step={1} required disabled={pending} />
        <label htmlFor="application-duration">Срок в днях (необязательно)</label>
        <input id="application-duration" name="durationDays" type="number" min={1} max={3650}
          step={1} disabled={pending} />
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

function ApplicationsList({ id, open, onSelection }: { id: string; open: boolean; onSelection: () => void }) {
  const navigate = useNavigate()
  const [applications, setApplications] = useState<TaskApplication[]>()
  const [error, setError] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const [confirmingId, setConfirmingId] = useState<number>()
  const [selecting, setSelecting] = useState(false)
  const [selectionError, setSelectionError] = useState('')
  const [discussing, setDiscussing] = useState<number>()
  const [discussionError, setDiscussionError] = useState<{ id: number; text: string }>()
  const [sort, setSort] = useState<'date' | 'price' | 'duration'>('date')
  const hasSelection = applications?.some((application) => application.selected)

  useEffect(() => {
    const controller = new AbortController()
    listApplications(id, controller.signal).then((value) => {
      if (!controller.signal.aborted) {
        setApplications(value)
      }
    }).catch(() => {
      if (!controller.signal.aborted) setError(true)
    })
    return () => controller.abort()
  }, [id, attempt])

  async function confirmSelection(applicationId: number) {
    if (selecting) return
    setSelecting(true)
    setSelectionError('')
    try {
      await selectApplication(id, applicationId)
      setConfirmingId(undefined)
      setApplications(undefined)
      setAttempt((current) => current + 1)
      onSelection()
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 409) {
        setConfirmingId(undefined)
        setSelectionError(applicationErrorMessage(failure, 'Отклики изменились. Список обновлён.'))
        setAttempt((current) => current + 1)
        onSelection()
      } else {
        setSelectionError('Не удалось выбрать исполнителя. Попробуйте ещё раз.')
      }
    } finally {
      setSelecting(false)
    }
  }

  async function discuss(applicationId: number) {
    if (discussing !== undefined) return
    setDiscussing(applicationId)
    setDiscussionError(undefined)
    try {
      const conversationId = await openConversation(id, applicationId)
      void navigate(`/messages/${conversationId}`)
    } catch (failure) {
      setDiscussionError({ id: applicationId, text: messageError(failure, 'Не удалось открыть диалог. Попробуйте ещё раз.') })
      if (failure instanceof ApiError && failure.status === 409) {
        setAttempt((current) => current + 1)
        onSelection()
      }
    } finally {
      setDiscussing(undefined)
    }
  }

  const groups = sort === 'price'
    ? (['FIXED', 'HOURLY'] as const).map((type) => ({
      title: pricingLabels[type],
      items: (applications ?? []).filter((item) => item.pricingType === type).sort((a, b) => a.price - b.price),
    }))
    : [{ title: '', items: sort === 'duration'
      ? [...(applications ?? [])].sort((a, b) => (a.durationDays ?? Infinity) - (b.durationDays ?? Infinity))
      : applications ?? [] }]
  const selected = applications?.find((application) => application.selected)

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
      {selected && (
        <p className="notice" role="status">Выбран исполнитель{' '}
          <Link to={`/freelancers/${selected.freelancerId}?task=${id}`}>
            {selected.profile.firstName} {selected.profile.lastName}
          </Link>
        </p>
      )}
      {applications && applications.length > 1 && (
        <div className="field-layout application-sort">
          <label htmlFor="application-sort">Сортировка откликов</label>
          <select id="application-sort" value={sort} onChange={(event) => setSort(event.target.value as typeof sort)}>
            <option value="date">Сначала новые</option>
            <option value="price">По цене внутри типа</option>
            <option value="duration">По сроку</option>
          </select>
        </div>
      )}
      {groups.filter(({ items }) => items.length > 0).map(({ title, items }) => (
        <div key={title} className="application-group">
          {title && <h3>{title}</h3>}
          <ul className="task-list">
            {items.map((application) => {
              const { id: applicationId, freelancerId, profile, selected: isSelected, state } = application
              return (
                <li key={applicationId} className={isSelected ? 'task-item expanded' : 'task-item'}>
                  <h3>{[profile.lastName, profile.firstName, profile.middleName].filter(Boolean).join(' ')}</h3>
                  <p className="field-note">{applicationStateLabel[state]} · {proposalDate(application.createdAt)}</p>
                  {profile.specialization && <p className="field-note">{profile.specialization}</p>}
                  {profile.skills?.length > 0 && <p className="field-note">{profile.skills.slice(0, 5).join(' · ')}</p>}
                  <p className="task-budget">{proposalPrice(application)} · {proposalDuration(application.durationDays)}</p>
                  <p className="task-description">{application.terms}</p>
                  <Link to={`/freelancers/${freelancerId}?task=${id}`}>Профиль исполнителя</Link>
                  {discussionError?.id === applicationId && <p className="error-message" role="alert">{discussionError.text}</p>}
                  {(application.conversationId !== null || (open && state === 'SENT')) && (
                    <div className="form-actions">
                      {application.conversationId !== null ? (
                        <Link to={`/messages/${application.conversationId}`}>Открыть диалог</Link>
                      ) : (
                        <button type="button" className="secondary" disabled={discussing !== undefined}
                          onClick={() => void discuss(applicationId)}>
                          {discussing === applicationId ? 'Открываем…' : 'Обсудить'}
                        </button>
                      )}
                      {open && state === 'SENT' && !hasSelection && confirmingId === undefined && (
                        <button type="button" className="secondary" onClick={() => {
                          setSelectionError('')
                          setConfirmingId(applicationId)
                        }}>Выбрать исполнителя</button>
                      )}
                    </div>
                  )}
                  {confirmingId === applicationId && (
                    <div>
                      <p className="field-note">Приём откликов завершится. Перед началом работы нужно согласовать условия с исполнителем.</p>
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
              )
            })}
          </ul>
        </div>
      ))}
    </section>
  )
}
