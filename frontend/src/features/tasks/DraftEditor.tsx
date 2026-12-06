import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useBlocker, useLocation, useNavigate, useParams } from 'react-router'
import { listTasks, publishTask, saveDraft, taskErrorMessage, type Task } from './tasksApi'

export function EditDraftPage() {
  const { id } = useParams()
  return <LoadDraft key={id} id={Number(id)} />
}

function LoadDraft({ id }: { id: number }) {
  const [draft, setDraft] = useState<Task | null>(null)
  const [errorMessage, setErrorMessage] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    listTasks(true, controller.signal).then((tasks) => {
      if (controller.signal.aborted) return
      const task = tasks.find((item) => item.id === id)
      if (!task || task.status !== 'DRAFT') {
        setErrorMessage('Этот черновик недоступен для редактирования.')
      } else {
        setDraft(task)
      }
    }).catch((error: unknown) => {
      if (!controller.signal.aborted) setErrorMessage(taskErrorMessage(error))
    })
    return () => controller.abort()
  }, [id])

  if (draft) return <DraftEditor draft={draft} />
  return (
    <main className="workspace workspace-narrow">
      <Link to="/tasks/mine">Мои задачи</Link>
      <h1>Редактирование черновика</h1>
      {errorMessage ? <p className="error-message" role="alert">{errorMessage}</p> : <p role="status">Загружаем черновик…</p>}
    </main>
  )
}

export function DraftEditor({ draft }: { draft?: Task }) {
  const navigate = useNavigate()
  const location = useLocation()
  const [title, setTitle] = useState(draft?.title ?? '')
  const [description, setDescription] = useState(draft?.description ?? '')
  const [pending, setPending] = useState<'save' | 'publish' | null>(null)
  const [savedValues, setSavedValues] = useState({ title, description })
  const [saveMessage, setSaveMessage] = useState(location.state?.saved ? 'Черновик сохранён.' : '')
  const [errorMessage, setErrorMessage] = useState<string>(location.state?.publicationError ?? '')
  const allowNavigation = useRef(false)
  const hasChanges = title !== savedValues.title || description !== savedValues.description
  const hasText = title.trim() !== '' || description.trim() !== ''
  const canPublish = title.trim() !== '' && description.trim() !== ''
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

  function goTo(path: string, state: Record<string, unknown>, replace = false) {
    allowNavigation.current = true
    void navigate(path, { state, replace })
  }

  async function save(publish: boolean) {
    if (pending || !hasText || (publish && !canPublish)) return
    setPending(publish ? 'publish' : 'save')
    setErrorMessage('')
    setSaveMessage('')
    let task: Task | undefined
    try {
      task = await saveDraft({ title, description }, draft?.id)
      setSavedValues({ title, description })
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

  return (
    <main className="workspace workspace-narrow">
      <Link to="/tasks/mine">Мои задачи</Link>
      <h1>{draft ? 'Редактирование черновика' : 'Новая задача'}</h1>
      <form className="field-layout editor-form" onSubmit={handleSubmit} aria-busy={pending !== null}>
        <label htmlFor="task-title">Название задачи</label>
        <input id="task-title" maxLength={255} value={title} disabled={pending !== null}
          onChange={(event) => {
            setTitle(event.target.value)
            setSaveMessage('')
          }} />
        <label htmlFor="task-description">Описание</label>
        <p id="description-hint" className="field-note">Что нужно сделать и какой результат вы хотите получить?</p>
        <textarea id="task-description" rows={8} value={description} disabled={pending !== null}
          aria-describedby="description-hint"
          onChange={(event) => {
            setDescription(event.target.value)
            setSaveMessage('')
          }} />
        {!canPublish && <p className="field-note">Для публикации заполните название и описание.</p>}
        {saveMessage && <p className="notice" role="status">{saveMessage}</p>}
        {draft && hasChanges && !pending && <p className="field-note">Есть несохранённые изменения.</p>}
        {errorMessage && <p className="error-message" role="alert">{errorMessage}</p>}
        <div className="form-actions">
          <button type="submit" className={canPublish ? 'secondary' : ''} disabled={pending !== null || !hasText}>
            {pending === 'save' ? 'Подождите…' : 'Сохранить черновик'}
          </button>
          <button type="button" disabled={pending !== null || !canPublish} onClick={() => void save(true)}>
            {pending === 'publish' ? 'Подождите…' : 'Опубликовать'}
          </button>
        </div>
      </form>
    </main>
  )
}
