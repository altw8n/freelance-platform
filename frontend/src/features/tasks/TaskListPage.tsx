import { useEffect, useState, type FormEvent } from 'react'
import { Link, useLocation, useSearchParams } from 'react-router'
import {
  budgetLabel, categoryLabels, listFeed, listMyTasks, pricingLabels, taskErrorMessage, taskStatusLabel,
  type Task, type TaskFeed, type TaskStatus,
} from './tasksApi'

const taskGroups: { status: TaskStatus; title: string }[] = [
  { status: 'DRAFT', title: 'Черновики' },
  { status: 'OPEN', title: 'Опубликованные · идёт поиск' },
  { status: 'AGREEMENT', title: taskStatusLabel.AGREEMENT },
  { status: 'IN_PROGRESS', title: taskStatusLabel.IN_PROGRESS },
  { status: 'REVIEW', title: taskStatusLabel.REVIEW },
  { status: 'COMPLETED', title: 'Завершённые' },
  { status: 'CANCELLED', title: 'Отменённые' },
]

export function TaskListPage({ mine }: { mine: boolean }) {
  return mine ? <MyTasksPage /> : <FeedPage />
}

function MyTasksPage() {
  const { state } = useLocation()
  const [tasks, setTasks] = useState<Task[] | null>(null)
  const [errorMessage, setErrorMessage] = useState('')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    listMyTasks(controller.signal).then((value) => {
      if (!controller.signal.aborted) setTasks(value)
    }).catch((error: unknown) => {
      if (!controller.signal.aborted) setErrorMessage(taskErrorMessage(error))
    })
    return () => controller.abort()
  }, [attempt])

  return (
    <main className="workspace">
      <div className="page-heading">
        <h1>Мои задачи</h1>
        <Link className="button" to="/tasks/new">Новая задача</Link>
      </div>
      {state?.published === true && <p className="notice page-notice" role="status">Задача опубликована.</p>}
      {errorMessage ? (
        <div>
          <p className="error-message" role="alert">{errorMessage}</p>
          <button type="button" className="secondary" onClick={() => {
            setErrorMessage('')
            setAttempt(attempt + 1)
          }}>Повторить</button>
        </div>
      ) : tasks === null ? (
        <p role="status">Загружаем задачи…</p>
      ) : tasks.length === 0 ? (
        <p className="empty-state">У вас пока нет задач.</p>
      ) : (
        <div className="task-groups">
          {taskGroups.map(({ status, title }) => {
            const group = tasks.filter((task) => task.status === status)
            if (group.length === 0) return null
            return (
              <section key={status} aria-labelledby={`tasks-${status}`}>
                <h2 id={`tasks-${status}`}>{title}</h2>
                <TaskList tasks={group} grouped />
              </section>
            )
          })}
        </div>
      )}
    </main>
  )
}

function FeedPage() {
  const [search, setSearch] = useSearchParams()
  const filters = new URLSearchParams(search)
  filters.delete('after')

  function applyFilters(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const next = new URLSearchParams()
    for (const field of ['q', 'category', 'pricingType', 'budget']) {
      const value = String(data.get(field) ?? '').trim()
      if (value) next.set(field, value)
    }
    setSearch(next)
  }

  return (
    <main className="workspace feed-page">
      <div className="page-heading"><div><p className="eyebrow">ОТКРЫТЫЕ ПРОЕКТЫ</p><h1>Лента задач</h1><p>Найдите задачу, которая подходит вашему опыту и интересам.</p></div></div>
      <div className="feed-layout">
      <aside className="feed-filter-rail" aria-label="Поиск и фильтры">
      <form className="feed-filters" key={`filters:${filters}`} onSubmit={applyFilters}>
        <h2>Поиск и фильтры</h2>
        <div className="field-layout feed-search">
          <label htmlFor="feed-query">Поиск по названию и описанию</label>
          <input id="feed-query" name="q" type="search" defaultValue={search.get('q') ?? ''} maxLength={120} />
        </div>
        <div className="field-layout">
          <label htmlFor="feed-category">Категория</label>
          <select id="feed-category" name="category" defaultValue={search.get('category') ?? ''}>
            <option value="">Все категории</option>
            {Object.entries(categoryLabels).map(([value, name]) => <option key={value} value={value}>{name}</option>)}
          </select>
        </div>
        <div className="field-layout">
          <label htmlFor="feed-pricing">Тип бюджета</label>
          <select id="feed-pricing" name="pricingType" defaultValue={search.get('pricingType') ?? ''}>
            <option value="">Любой</option>
            {Object.entries(pricingLabels).map(([value, name]) => <option key={value} value={value}>{name}</option>)}
          </select>
        </div>
        <div className="field-layout">
          <label htmlFor="feed-budget">Бюджет</label>
          <select id="feed-budget" name="budget" defaultValue={search.get('budget') ?? ''}>
            <option value="">Любой</option>
            <option value="KNOWN">Сумма указана</option>
            <option value="UNKNOWN">Без указанной суммы</option>
          </select>
        </div>
        <div className="form-actions feed-filter-actions">
          <button type="submit">Найти задачи</button>
          {filters.size > 0 && <Link to="/tasks">Сбросить фильтры</Link>}
        </div>
      </form>
      </aside>
      <FeedResults key={`results:${search}`} query={search.toString()} />
      </div>
    </main>
  )
}

function FeedResults({ query }: { query: string }) {
  const [page, setPage] = useState<TaskFeed>()
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    const controller = new AbortController()
    listFeed(query, controller.signal).then((value) => {
      if (!controller.signal.aborted) setPage(value)
    }).catch((failure: unknown) => {
      if (!controller.signal.aborted) setError(taskErrorMessage(failure))
    })
    return () => controller.abort()
  }, [query, attempt])

  const first = new URLSearchParams(query)
  first.delete('after')
  const next = new URLSearchParams(first)
  if (page?.nextCursor) next.set('after', page.nextCursor)

  if (error) return (
    <div>
      <p className="error-message" role="alert">{error}</p>
      <button type="button" className="secondary" onClick={() => {
        setError('')
        setAttempt((current) => current + 1)
      }}>Повторить</button>
    </div>
  )
  if (!page) return <p role="status">Загружаем задачи…</p>
  return (
    <>
      {page.items.length ? <TaskList tasks={page.items} /> : <p className="empty-state">Подходящих задач пока нет.</p>}
      {(page.nextCursor || new URLSearchParams(query).has('after')) && (
        <nav className="form-actions feed-pagination" aria-label="Страницы ленты">
          {new URLSearchParams(query).has('after') && <Link to={`/tasks?${first}`}>На первую страницу</Link>}
          {page.nextCursor && <Link to={`/tasks?${next}`}>Следующая страница</Link>}
        </nav>
      )}
    </>
  )
}

const publicationDate = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'medium' })
const plural = new Intl.PluralRules('ru-RU')

function TaskList({ tasks, grouped = false }: { tasks: Task[]; grouped?: boolean }) {
  return <ul className="task-list">{tasks.map((task) => <TaskItem key={task.id} task={task} grouped={grouped} />)}</ul>
}

function TaskItem({ task, grouped }: { task: Task; grouped: boolean }) {
  const [expanded, setExpanded] = useState(false)
  const isDraft = task.status === 'DRAFT'
  const description = task.description?.trim() ?? ''
  const characters = Array.from(description)
  const hasPreview = characters.length > 180 || description.split('\n').length > 3
  const preview = hasPreview ? characters.slice(0, 180).join('').split('\n').slice(0, 3).join('\n').trimEnd() + '…' : description
  const descriptionId = `task-description-${task.id}`
  const Heading = grouped ? 'h3' : 'h2'
  const budget = budgetLabel(task.budget)

  return (
    <li className={expanded ? 'task-item expanded' : 'task-item'}>
      <Heading>
        {isDraft ? (task.title ?? 'Без названия') : (
          <Link to={`/tasks/${task.id}`}>{task.title ?? 'Без названия'}</Link>
        )}
      </Heading>
      {budget && <p className="task-budget">{budget}</p>}
      {grouped && task.status === 'AGREEMENT' && <p className="field-note">Исполнитель выбран. Следующий шаг — согласовать условия.</p>}
      {grouped && ['AGREEMENT', 'IN_PROGRESS', 'REVIEW', 'COMPLETED'].includes(task.status) &&
        <Link to={`/tasks/${task.id}/terms`}>Условия заказа</Link>}
      {grouped && <Link to={`/tasks/${task.id}/result`}>{isDraft ? 'История и отмена' : 'Результат и история'}</Link>}
      {!isDraft && (
        <p className="field-note">
          {[
            task.category && categoryLabels[task.category],
            task.estimatedDays && `Срок: ${task.estimatedDays} дн.`,
            task.publishedAt && publicationDate.format(new Date(task.publishedAt)),
            `${task.applicationCount} ${plural.select(task.applicationCount) === 'one' ? 'отклик' : plural.select(task.applicationCount) === 'few' ? 'отклика' : 'откликов'}`,
          ].filter(Boolean).join(' · ')}
        </p>
      )}
      {description && <p id={descriptionId} className="task-description">{expanded ? description : preview}</p>}
      {isDraft ? (
        <Link className="task-edit" to={`/tasks/${task.id}/edit`}>Редактировать</Link>
      ) : hasPreview && (
        <button type="button" className="text-button task-disclosure" aria-expanded={expanded}
          aria-controls={descriptionId} onClick={() => setExpanded(!expanded)}>
          {expanded ? 'Свернуть' : 'Читать полностью'}<span aria-hidden="true" className="disclosure-chevron" />
        </button>
      )}
    </li>
  )
}
