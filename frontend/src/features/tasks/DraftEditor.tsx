import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useBlocker, useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../api'
import { AiDraftAssistant } from './AiDraftAssistant'
import {
  categoryLabels, experienceLabels, loadEditableTask, pricingLabels, publishTask, saveDraft, taskErrorMessage,
  type PricingType, type Task, type TaskBudget, type TaskOptions,
} from './tasksApi'

const maxBudget = 2_147_483_647

type EditorFields = {
  title: string
  description: string
  pricingType: PricingType
  amount: string
  hourlyMin: string
  hourlyMax: string
  openToOffers: boolean
  category: NonNullable<TaskOptions['category']> | ''
  experienceLevel: NonNullable<TaskOptions['experienceLevel']> | ''
  estimatedDays: string
}

function initialFields(task?: Task): EditorFields {
  return {
    title: task?.title ?? '',
    description: task?.description ?? '',
    pricingType: task?.budget.pricingType ?? 'FIXED',
    amount: String(task?.budget.amount ?? ''),
    hourlyMin: String(task?.budget.hourlyMin ?? ''),
    hourlyMax: String(task?.budget.hourlyMax ?? ''),
    openToOffers: task?.budget.type === 'OPEN_TO_OFFERS',
    category: task?.category ?? '',
    experienceLevel: task?.experienceLevel ?? '',
    estimatedDays: String(task?.estimatedDays ?? ''),
  }
}

function invalidInteger(value: string, max: number): boolean {
  return value !== '' && (!/^\d+$/.test(value) || Number(value) < 1 || Number(value) > max)
}

function budgetFrom(fields: EditorFields): TaskBudget | undefined {
  const { pricingType } = fields
  if (fields.openToOffers) return { pricingType, type: 'OPEN_TO_OFFERS' }
  if (pricingType === 'FIXED') {
    const amount = fields.amount.trim()
    if (invalidInteger(amount, maxBudget)) return undefined
    return amount ? { pricingType, type: 'FIXED', amount: Number(amount) } : { pricingType, type: 'UNSPECIFIED' }
  }

  const min = fields.hourlyMin.trim()
  const max = fields.hourlyMax.trim()
  if (invalidInteger(min, maxBudget) || invalidInteger(max, maxBudget)) return undefined
  if (min && max && Number(max) < Number(min)) return undefined
  return {
    pricingType,
    type: min && max ? 'HOURLY_RANGE' : 'UNSPECIFIED',
    hourlyMin: min ? Number(min) : null,
    hourlyMax: max ? Number(max) : null,
  }
}

export function EditDraftPage() {
  const { id } = useParams()
  return <LoadTask key={id} id={Number(id)} />
}

function LoadTask({ id }: { id: number }) {
  const [task, setTask] = useState<Task>()
  const [errorMessage, setErrorMessage] = useState('')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    loadEditableTask(id, controller.signal).then((value) => {
      if (!controller.signal.aborted) setTask(value)
    }).catch((error: unknown) => {
      if (!controller.signal.aborted) setErrorMessage(taskErrorMessage(error))
    })
    return () => controller.abort()
  }, [id, attempt])

  if (task) return <DraftEditor draft={task} />
  return (
    <main className="workspace workspace-narrow">
      <Link to="/tasks/mine">Мои задачи</Link>
      <h1>Редактирование задачи</h1>
      {errorMessage ? (
        <div>
          <p className="error-message" role="alert">{errorMessage}</p>
          <div className="form-actions">
            <Link to={`/tasks/${id}`}>Открыть задачу</Link>
            <button type="button" className="secondary" onClick={() => {
              setErrorMessage('')
              setAttempt((current) => current + 1)
            }}>Повторить</button>
          </div>
        </div>
      ) : <p role="status">Загружаем задачу…</p>}
    </main>
  )
}

export function DraftEditor({ draft }: { draft?: Task }) {
  const navigate = useNavigate()
  const { state } = useLocation()
  const [fields, setFields] = useState(() => initialFields(draft))
  const [savedFields, setSavedFields] = useState(fields)
  const [version, setVersion] = useState(draft?.publicationVersion)
  const [pending, setPending] = useState<'save' | 'publish' | null>(null)
  const [saveMessage, setSaveMessage] = useState(state?.saved ? 'Черновик сохранён.' : '')
  const [errorMessage, setErrorMessage] = useState<string>(state?.publicationError ?? '')
  const [stale, setStale] = useState(false)
  const allowNavigation = useRef(false)
  const isOpen = draft?.status === 'OPEN'
  const hasChanges = Object.keys(fields).some((key) => fields[key as keyof EditorFields] !== savedFields[key as keyof EditorFields])
  const titleLength = fields.title.trim().length
  const descriptionLength = fields.description.trim().length
  const hasText = titleLength > 0 || descriptionLength > 0
  const days = fields.estimatedDays.trim()
  const invalidDays = invalidInteger(days, 3650)
  const budget = budgetFrom(fields)
  const canSave = hasText && Boolean(budget) && !invalidDays
  const titleReady = titleLength >= 8 && titleLength <= 120
  const descriptionReady = descriptionLength >= 40 && descriptionLength <= 20_000
  const canPublish = canSave && titleReady && descriptionReady && budget?.type !== 'UNSPECIFIED'
  const blocker = useBlocker(({ currentLocation, nextLocation }) =>
    !allowNavigation.current && hasChanges && currentLocation.pathname !== nextLocation.pathname)

  useEffect(() => {
    if (blocker.state !== 'blocked') return
    if (window.confirm('Есть несохранённые изменения. Уйти со страницы?')) {
      blocker.proceed()
    } else {
      blocker.reset()
    }
  }, [blocker])

  useEffect(() => {
    if (!hasChanges) return
    function warnBeforeLeaving(event: BeforeUnloadEvent) {
      if (!allowNavigation.current) event.preventDefault()
    }
    window.addEventListener('beforeunload', warnBeforeLeaving)
    return () => window.removeEventListener('beforeunload', warnBeforeLeaving)
  }, [hasChanges])

  function update<K extends keyof EditorFields>(name: K, value: EditorFields[K]) {
    setFields((current) => ({ ...current, [name]: value }))
    setSaveMessage('')
  }

  function goTo(path: string, nextState: Record<string, unknown>, replace = false) {
    allowNavigation.current = true
    void navigate(path, { state: nextState, replace })
  }

  async function save(publish: boolean) {
    if (pending || stale || !canSave || !budget || ((publish || isOpen) && !canPublish)) return
    setPending(publish ? 'publish' : 'save')
    setErrorMessage('')
    setSaveMessage('')
    let task: Task | undefined
    try {
      task = await saveDraft({
        title: fields.title,
        description: fields.description,
        budget,
        expectedVersion: isOpen ? version : undefined,
        options: {
          category: fields.category || null,
          experienceLevel: fields.experienceLevel || null,
          estimatedDays: days ? Number(days) : null,
        },
      }, draft?.id)
      const saved = initialFields(task)
      setFields(saved)
      setSavedFields(saved)
      setVersion(task.publicationVersion)
      if (publish) {
        await publishTask(task.id)
        goTo('/tasks/mine', { published: true }, true)
      } else if (draft === undefined) {
        goTo(`/tasks/${task.id}/edit`, { saved: true }, true)
      } else {
        setSaveMessage('Изменения сохранены.')
      }
    } catch (error) {
      const message = taskErrorMessage(error)
      if (publish && task && !draft) {
        goTo(`/tasks/${task.id}/edit`, { saved: true, publicationError: message }, true)
      } else {
        if (publish && task) setSaveMessage('Черновик сохранён.')
        if (isOpen && error instanceof ApiError && error.status === 409) {
          const latest = await loadEditableTask(draft.id, new AbortController().signal).catch(() => undefined)
          setStale(latest?.publicationVersion !== version)
        }
        setErrorMessage(message)
      }
    } finally {
      setPending(null)
    }
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    void save(false)
  }

  const hourly = fields.pricingType === 'HOURLY'
  const title = isOpen ? 'Редактирование задачи' : draft ? 'Редактирование черновика' : 'Новая задача'
  return (
    <main className="workspace workspace-narrow">
      <Link to={isOpen ? `/tasks/${draft.id}` : '/tasks/mine'}>{isOpen ? 'К задаче' : 'Мои задачи'}</Link>
      <h1>{title}</h1>
      <div className="task-editor-layout">
      <form className="field-layout editor-form task-editor-form" onSubmit={handleSubmit} aria-busy={pending !== null}>
        <label htmlFor="task-title">Название задачи</label>
        <input id="task-title" maxLength={isOpen ? Math.max(120, savedFields.title.length) : 255} value={fields.title} disabled={pending !== null}
          aria-describedby="task-title-hint" placeholder="Например, Telegram-бот для записи клиентов"
          onChange={(event) => update('title', event.target.value)} />
        <p id="task-title-hint" className="field-note">Для публикации от 8 до 120 символов.</p>
        <AiDraftAssistant initialIdea={fields.description || fields.title} disabled={pending !== null || stale} onApply={(text) => {
          if (fields.description.trim() && !window.confirm('Заменить текущее описание предложенным черновиком?')) return
          update('description', text)
        }} />
        <label htmlFor="task-description">Описание</label>
        <p id="description-hint" className="field-note">
          Расскажите, что нужно сделать, какой результат ожидаете, какие материалы уже есть и какие ограничения важны.
          Для публикации нужно от 40 до 20 000 символов.
        </p>
        <textarea id="task-description" rows={8} maxLength={Math.max(20_000, savedFields.description.length)}
          value={fields.description} disabled={pending !== null}
          aria-describedby="description-hint" onChange={(event) => update('description', event.target.value)} />
        <label htmlFor="task-pricing">Тип бюджета</label>
        <select id="task-pricing" value={fields.pricingType} disabled={pending !== null}
          onChange={(event) => update('pricingType', event.target.value as PricingType)}>
          {Object.entries(pricingLabels).map(([value, name]) => <option key={value} value={value}>{name}</option>)}
        </select>
        {(hourly ? [
          { name: 'hourlyMin', label: 'Минимальная ставка, ₽/час' },
          { name: 'hourlyMax', label: 'Максимальная ставка, ₽/час' },
        ] as const : [{ name: 'amount', label: 'Бюджет, ₽ за работу' }] as const).map(({ name, label }) => (
          <div key={name} className="field-layout">
            <label htmlFor={`task-${name}`}>{label}</label>
            <input id={`task-${name}`} type="text" inputMode="numeric" value={fields[name]}
              disabled={pending !== null || fields.openToOffers} aria-invalid={!budget}
              aria-describedby={budget ? undefined : 'budget-error'} onChange={(event) => update(name, event.target.value)} />
          </div>
        ))}
        {!budget && <p id="budget-error" className="error-message" role="alert">
          {hourly ? 'Введите целые положительные ставки. Максимальная ставка должна быть не ниже минимальной.' : 'Укажите целую сумму от 1 до 2 147 483 647 ₽.'}
        </p>}
        <div className="budget-option">
          <input id="task-open-budget" type="checkbox" checked={fields.openToOffers} disabled={pending !== null}
            onChange={(event) => update('openToOffers', event.target.checked)} />
          <label htmlFor="task-open-budget">{hourly ? 'Ставка обсуждается' : 'Бюджет обсуждается'}</label>
        </div>
        <label htmlFor="task-category">Категория (необязательно)</label>
        <select id="task-category" value={fields.category} disabled={pending !== null}
          onChange={(event) => update('category', event.target.value as EditorFields['category'])}>
          <option value="">Не выбрана</option>
          {Object.entries(categoryLabels).map(([value, name]) => <option key={value} value={value}>{name}</option>)}
        </select>
        <label htmlFor="task-experience">Уровень исполнителя</label>
        <select id="task-experience" value={fields.experienceLevel} disabled={pending !== null}
          onChange={(event) => update('experienceLevel', event.target.value as EditorFields['experienceLevel'])}>
          <option value="">Не важно</option>
          {Object.entries(experienceLabels).map(([value, name]) => <option key={value} value={value}>{name}</option>)}
        </select>
        <label htmlFor="task-days">Предполагаемый срок в днях (необязательно)</label>
        <input id="task-days" type="text" inputMode="numeric" value={fields.estimatedDays} disabled={pending !== null}
          aria-invalid={invalidDays} aria-describedby={invalidDays ? 'task-days-error' : undefined}
          onChange={(event) => update('estimatedDays', event.target.value)} />
        {invalidDays && <p id="task-days-error" className="error-message" role="alert">Укажите срок от 1 до 3650 дней.</p>}
        {budget?.type === 'UNSPECIFIED' && <p className="field-note">Для публикации заполните бюджет или выберите «Обсуждается».</p>}
        {saveMessage && <p className="notice" role="status">{saveMessage}</p>}
        {draft && hasChanges && !pending && <p className="field-note">Есть несохранённые изменения.</p>}
        {errorMessage && <p className="error-message" role="alert">{errorMessage}</p>}
        {stale && <Link to={`/tasks/${draft?.id}`}>Открыть актуальную задачу</Link>}
        <div className="form-actions">
          <button type="submit" className={canPublish && !isOpen ? 'secondary' : ''}
            disabled={pending !== null || stale || !(isOpen ? canPublish : canSave)}>
            {pending === 'save' ? 'Подождите…' : isOpen ? 'Сохранить изменения' : 'Сохранить черновик'}
          </button>
          {!isOpen && (
            <button type="button" disabled={pending !== null || !canPublish} onClick={() => void save(true)}>
              {pending === 'publish' ? 'Подождите…' : 'Опубликовать'}
            </button>
          )}
        </div>
      </form>
      <aside className="task-editor-aside">
        <p className="eyebrow">ПОДГОТОВКА</p>
        <h2>Публикация задачи</h2>
        <p>Заполните описание и определите бюджет. Черновик можно сохранить и вернуться к нему позже.</p>
        <ol className="editor-checklist">
          <li className={titleReady ? 'is-ready' : ''}><span aria-hidden="true">{titleReady ? '✓' : '01'}</span><div><strong>Название</strong><small>{titleReady ? 'Готово' : 'От 8 до 120 символов'}</small></div></li>
          <li className={descriptionReady ? 'is-ready' : ''}><span aria-hidden="true">{descriptionReady ? '✓' : '02'}</span><div><strong>Описание</strong><small>{descriptionReady ? 'Готово' : 'От 40 символов'}</small></div></li>
          <li className={canPublish ? 'is-ready' : ''}><span aria-hidden="true">{canPublish ? '✓' : '03'}</span><div><strong>Бюджет</strong><small>{canPublish ? 'Готово' : 'Укажите сумму или выберите «Обсуждается»'}</small></div></li>
        </ol>
        <p className="field-note">Публикация не обязывает выбрать отклик. Условия работы стороны согласуют отдельно.</p>
      </aside>
      </div>
    </main>
  )
}
