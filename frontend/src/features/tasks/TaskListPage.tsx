import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router'
import { listTasks, taskErrorMessage, type Task } from './tasksApi'

const budgetCurrency = new Intl.NumberFormat('ru-RU', {
  style: 'currency', currency: 'RUB', maximumFractionDigits: 0,
})

export function TaskListPage({ mine }: { mine: boolean }) {
  const { state } = useLocation()
  const [tasks, setTasks] = useState<Task[] | null>(null)
  const [errorMessage, setErrorMessage] = useState('')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    listTasks(mine, controller.signal).then(setTasks).catch((error: unknown) => {
      if (!controller.signal.aborted) setErrorMessage(taskErrorMessage(error))
    })
    return () => controller.abort()
  }, [mine, attempt])

  return (
    <main className="workspace">
      <div className="page-heading">
        <h1>{mine ? 'Мои задачи' : 'Лента задач'}</h1>
        {mine && <Link className="button" to="/tasks/new">Новая задача</Link>}
      </div>
      {mine && state?.published === true && <p className="notice page-notice" role="status">Задача опубликована.</p>}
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
        <p className="empty-state">{mine ? 'У вас пока нет задач.' : 'Пока нет опубликованных задач.'}</p>
      ) : mine ? (
        <div className="task-groups">
          <section aria-labelledby="drafts-title">
            <h2 id="drafts-title">Черновики</h2>
            <TaskList tasks={tasks.filter((task) => task.status === 'DRAFT')} grouped empty="У вас пока нет черновиков." />
          </section>
          <section aria-labelledby="published-title">
            <h2 id="published-title">Опубликованные</h2>
            <TaskList tasks={tasks.filter((task) => task.status === 'PUBLISHED')} grouped empty="У вас пока нет опубликованных задач." />
          </section>
        </div>
      ) : <TaskList tasks={tasks} />}
    </main>
  )
}

function TaskList({ tasks, grouped = false, empty }: { tasks: Task[]; grouped?: boolean; empty?: string }) {
  if (tasks.length === 0) return <p className="empty-state">{empty}</p>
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

  return (
    <li className={expanded ? 'task-item expanded' : 'task-item'}>
      <Heading>{task.title ?? 'Без названия'}</Heading>
      {task.budget?.type === 'FIXED' && <p className="task-budget">{budgetCurrency.format(task.budget.amount)}</p>}
      {task.budget?.type === 'OPEN_TO_OFFERS' && <p className="task-budget">Жду предложений по бюджету</p>}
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
